package com.wangzan101.mika.direct

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.cap.phone.DeviceKeys
import com.wangzan101.mika.cap.phone.PhoneServices
import com.wangzan101.mika.cap.phone.a11y.AndroidScreen
import com.wangzan101.mika.cap.phone.a11y.AppCopyReader
import com.wangzan101.mika.cap.phone.a11y.CalendarBulkWriter
import com.wangzan101.mika.cap.phone.a11y.LazyPhoneScreen
import com.wangzan101.mika.cap.phone.a11y.PhoneUnavailable
import com.wangzan101.mika.cap.phone.a11y.ScreenAccessibility
import com.wangzan101.mika.cap.phone.a11y.launchableApps
import com.wangzan101.mika.cap.phone.display.AgentDisplay
import com.wangzan101.mika.cap.phone.display.LazyAgentDisplay
import com.wangzan101.mika.cap.phone.shell.ShellBinding
import com.wangzan101.mika.core.action.ActionExecutor
import com.wangzan101.mika.core.action.ActionOutcome
import com.wangzan101.mika.core.action.ActionRecorder
import com.wangzan101.mika.core.action.Origin
import com.wangzan101.mika.core.assembly.toolDispatcher
import com.wangzan101.mika.core.cap.phone.AppPacePlan
import com.wangzan101.mika.core.cap.phone.PHONE
import com.wangzan101.mika.core.device.shell.AccessibilityRepair
import com.wangzan101.mika.core.model.Part
import com.wangzan101.mika.core.remote.DirectPort
import com.wangzan101.mika.core.remote.DirectResult
import com.wangzan101.mika.core.remote.RemoteToolError
import com.wangzan101.mika.core.run.Attendance
import com.wangzan101.mika.core.run.RunId
import com.wangzan101.mika.core.run.RunOrigin
import com.wangzan101.mika.core.run.RunProvenance
import com.wangzan101.mika.core.run.RunSpec
import com.wangzan101.mika.core.run.record.RunSink
import com.wangzan101.mika.core.safety.guard.OperationGuards
import com.wangzan101.mika.core.screen.uistate.AppAccessScreenPort
import com.wangzan101.mika.diag.MikaLog
import com.wangzan101.mika.settings.DirectControlSettings
import com.wangzan101.mika.settings.FeatureFlags
import com.wangzan101.mika.settings.Prerequisites
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicInteger

/**
 * DroidDive Direct Control session (fork addition).
 *
 * One session at a time: it holds the phone seat (refusing to open while a Mika agent
 * task is using a display), a background virtual display, and a [toolDispatcher]
 * restricted to the phone capability, executed through [ActionExecutor] with
 * [Origin.McpTool] — the same guards, confirmation gate and forbidden-apps list a
 * Mika task gets, but no internal model. Risky steps are blocked by the gate
 * (confirmation_required) and can never be approved from MCP.
 *
 * The session closes itself after [IDLE_TIMEOUT_MS] without a tool call, releasing
 * the display and the shell binding.
 */
class DirectControlManager(
    context: Context,
    private val settings: DirectControlSettings,
) : DirectPort {

    private val app = context.applicationContext as MikaApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val step = AtomicInteger(0)

    private class Session(
        val executor: ActionExecutor?,
        val display: LazyAgentDisplay?,
        val shellBinding: ShellBinding?,
        val openedAt: Long,
        val mode: String = MODE_BACKGROUND,
        val main: MainScreenDriver? = null,
    ) {
        @Volatile var lastUsedAt: Long = openedAt
    }

    @Volatile private var session: Session? = null
    private var idleJob: Job? = null

    override val enabled: Boolean get() = settings.enabled.value

    override fun status(): JsonObject = buildJsonObject {
        put("ok", true)
        put("direct_control_enabled", enabled)
        put("session_open", session != null)
        val webhook = DirectWebhook.config(java.io.File(app.filesDir, "direct-chat"))
        put("webhook_registered", webhook != null)
        webhook?.let { put("webhook_url", it.url) }
        put("agent_online", DirectWebhook.agentOnline.value)
        put("push_subscribers", com.wangzan101.mika.core.mcp.McpPush.subscriberCount)
        session?.let {
            put("mode", it.mode)
            put("display_id", it.display?.current?.displayId ?: if (it.mode == MODE_MAIN) 0 else -1)
            put("idle_timeout_ms", IDLE_TIMEOUT_MS)
            put("last_used_ms_ago", System.currentTimeMillis() - it.lastUsedAt)
        }
    }

    override suspend fun open(mode: String): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone. Ask the user to enable it in DroidDive settings (Connect AI).")
        val wanted = if (mode == MODE_MAIN) MODE_MAIN else MODE_BACKGROUND
        lock.withLock {
            session?.let {
                if (it.mode != wanted) {
                    throw RemoteToolError(
                        "A Direct session is already open in ${it.mode} mode. Call direct_close first, " +
                            "then direct_open with mode=$wanted."
                    )
                }
                it.lastUsedAt = System.currentTimeMillis(); return statusLocked(reused = true)
            }
            // One seat: never share the phone with a running Mika agent task.
            if (app.taskState.runs.value.any { it.displayId.value >= 0 }) {
                throw RemoteToolError("A Mika agent task is using the phone display right now. Wait for it to finish, then call direct_open again.")
            }
            session = if (wanted == MODE_MAIN) buildMainSession() else buildSession()
            scheduleIdleClose()
            MikaLog.i(TAG, "direct session opened")
            return statusLocked(reused = false)
        }
    }

    override suspend fun close(): JsonObject {
        lock.withLock { closeLocked("closed by client") }
        return buildJsonObject { put("ok", true); put("session_open", false) }
    }

    /** Called when the user turns the Direct Control switch off. */
    fun shutdown() {
        scope.launch { lock.withLock { closeLocked("switch turned off") } }
    }

    override suspend fun callTool(name: String, args: JsonObject): DirectResult {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        val s = lock.withLock {
            session ?: run {
                if (app.taskState.runs.value.any { it.displayId.value >= 0 }) {
                    throw RemoteToolError("A Mika agent task is using the phone display right now. Wait for it to finish, then retry.")
                }
                buildSession().also { session = it; scheduleIdleClose() }
            }
        }
        s.lastUsedAt = System.currentTimeMillis()
        if (s.mode == MODE_MAIN) {
            val driver = s.main ?: throw RemoteToolError("main_screen_unavailable: main session has no driver.")
            val result = driver.callTool(name, args)
            s.lastUsedAt = System.currentTimeMillis()
            return result
        }
        val executor = s.executor ?: throw RemoteToolError("phone_unavailable: session has no executor.")
        val call = Part.ToolCall("direct-${step.incrementAndGet()}", name, args.toString())
        val outcome = try {
            executor.run(call, Origin.McpTool(step.get()))
        } catch (e: PhoneUnavailable) {
            throw RemoteToolError("phone_unavailable: ${e.hint}")
        }
        s.lastUsedAt = System.currentTimeMillis()
        return when (outcome) {
            is ActionOutcome.Ran -> DirectResult(
                outcome.content,
                outcome.exec.image ?: outcome.exec.frame,
            )
            is ActionOutcome.Refused -> DirectResult(buildJsonObject {
                outcome.content.forEach { (k, v) -> put(k, v) }
                put("executed", false)
                put("refusal_code", outcome.code)
            })
            is ActionOutcome.Cancelled -> DirectResult(buildJsonObject {
                put("ok", false); put("error", "cancelled"); put("executed", false)
            })
        }
    }

    private fun statusLocked(reused: Boolean): JsonObject = buildJsonObject {
        put("ok", true)
        put("session_open", true)
        put("reused", reused)
        put("mode", session?.mode ?: MODE_BACKGROUND)
        put("display_id", session?.display?.current?.displayId ?: if (session?.mode == MODE_MAIN) 0 else -1)
        put("idle_timeout_ms", IDLE_TIMEOUT_MS)
        put("note", if (session?.mode == MODE_MAIN)
            "MAIN screen session is open: phone_* tools drive the user's own screen live. " +
                "Stop at once if the user touches the screen (calls then fail with user_took_over). Verify, then direct_close."
        else
            "Background display session is open. Read with phone_observe, act with phone_tap/phone_run, verify, then direct_close.")
    }

    private fun scheduleIdleClose() {
        idleJob?.cancel()
        idleJob = scope.launch {
            while (true) {
                delay(IDLE_CHECK_MS)
                val s = session ?: return@launch
                if (System.currentTimeMillis() - s.lastUsedAt >= IDLE_TIMEOUT_MS) {
                    lock.withLock { if (session === s) closeLocked("idle timeout") }
                    return@launch
                }
            }
        }
    }

    private fun closeLocked(reason: String) {
        val s = session ?: return
        session = null
        idleJob?.cancel()
        idleJob = null
        runCatching { s.main?.close() }
        runCatching { s.display?.current?.release() }
            .onFailure { MikaLog.w(TAG, "direct display release failed", it) }
        runCatching { PhoneServices.of(app).sharedShell.release() }
            .onFailure { MikaLog.w(TAG, "direct shell release failed", it) }
        MikaLog.i(TAG, "direct session closed: $reason")
    }

    /**
     * Build the session: shell helper + accessibility + lazy background display +
     * app-access guard, mirroring how a task assembles its phone port, then a
     * phone-only dispatcher behind the standard action executor.
     */
    private suspend fun buildSession(): Session {
        if (Build.VERSION.SDK_INT < Prerequisites.MIN_SDK) {
            throw RemoteToolError("phone_unavailable: Android ${Prerequisites.MIN_SDK}+ is required for phone control.")
        }
        val phoneServices = PhoneServices.of(app)
        val metrics = DisplayMetrics().also {
            app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(it)
        }
        val pace = AppPacePlan(FeatureFlags.get(app).operatingPace(), FeatureFlags.get(app).appPaceOverrides())
        val binding = phoneServices.sharedShell.acquire()
        try {
            val shell = withTimeoutOrNull(SHELL_WAIT_MS) { binding.shell.filterNotNull().first() }
                ?: throw RemoteToolError(
                    "phone_unavailable: the phone helper is not running. Ask the user to open DroidDive and " +
                        "finish phone-control setup (wireless debugging pairing), then retry direct_open."
                )
            val a11y = AccessibilityRepair.awaitService(
                ScreenAccessibility.instance, phoneServices.recovery.accessibilityRepair.phase, A11Y_WAIT_MS,
            ) ?: throw RemoteToolError(
                "phone_unavailable: the accessibility service is not running. Ask the user to enable " +
                    "DroidDive in Android Accessibility settings, then retry direct_open."
            )
            val display = LazyAgentDisplay(metrics.widthPixels, metrics.heightPixels, sizeOf = { it.width to it.height }) {
                withContext(Dispatchers.IO) {
                    AgentDisplay(shell, metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
                        app.getSystemService(DisplayManager::class.java))
                }
            }
            val androidScreen = AndroidScreen(
                a11y, shell, display,
                checkOtherTasks = true,
                typing = { pkg -> pace.of(pkg).typing() },
                appAccess = app.appAccess,
            )
            val lazyScreen = LazyPhoneScreen(
                metrics.widthPixels, metrics.heightPixels,
                listApps = { withContext(Dispatchers.IO) { launchableApps(app.packageManager, app.packageName) } },
                appCopies = {
                    phoneServices.hub.shell.value?.let { s ->
                        withContext(Dispatchers.IO) {
                            runCatching { AppCopyReader.read(s, launchableApps(app.packageManager, app.packageName)) }.getOrNull()
                        }
                    }.orEmpty()
                },
                canShareAudio = true, canShareImage = true, canShareVideo = true,
                calendarBulkWriter = { events -> withContext(Dispatchers.IO) { CalendarBulkWriter.insert(app, events) } },
                deviceKey = DeviceKeys(app)::press,
            ) { androidScreen }
            val accessedPhone = AppAccessScreenPort(
                lazyScreen, app.appAccess,
                packages = { androidScreen.accessPackages() },
                protectedUi = { app.appAccess.sensitiveUi },
                ownPackage = app.packageName,
                windowToken = { ScreenAccessibility.windowGeneration() },
            )
            val spec = RunSpec(
                RunId("direct-control"), "Direct Control session (external agent)", "direct-control",
                provenance = RunProvenance(RunOrigin.Mcp, Attendance.Reachable),
                capabilities = setOf(PHONE),
            )
            val dispatcher = toolDispatcher(
                accessedPhone,
                visionEnabled = false,
                stableRefs = true, inlineScreen = true, adaptiveVision = false,
                appPacing = { pace.appPacing() },
                appTempo = { pace.of(it).tempo },
                appCapped = { pace.capped(it) },
                runSpec = spec,
            )
            // Always-ask approval: risky steps hit the confirmation gate and are blocked;
            // nothing here can approve them from the MCP side.
            val approval = app.approvalControl.start(alwaysAsk = true)
            val executor = ActionExecutor(
                dispatcher, OperationGuards(), approval.gate(),
                gate = { /* no lock gate: background display only, main screen untouched */ },
                recorder = ActionRecorder(RunSink.NONE),
                offScreen = dispatcher.offScreenGuard(),
                approvals = approval,
                provenance = spec.provenance,
                selfPackage = app.packageName,
                autonomous = false,
            )
            return Session(executor, display, binding, System.currentTimeMillis())
        } catch (e: Exception) {
            runCatching { phoneServices.sharedShell.release() }
            throw e
        }
    }

    /**
     * Main-screen session: no virtual display, no shell helper needed. Requires the
     * accessibility service; the driver shows an indicator chip and pauses if the
     * user touches the screen.
     */
    private suspend fun buildMainSession(): Session {
        val a11y = AccessibilityRepair.awaitService(
            ScreenAccessibility.instance, PhoneServices.of(app).recovery.accessibilityRepair.phase, A11Y_WAIT_MS,
        ) ?: throw RemoteToolError(
            "phone_unavailable: the accessibility service is not running. Ask the user to enable " +
                "DroidDive in Android Accessibility settings, then retry direct_open."
        )
        val driver = MainScreenDriver(app)
        driver.start()
        return Session(null, null, null, System.currentTimeMillis(), MODE_MAIN, driver)
    }

    // ---------- Direct Chat / Muse provider inbox ----------

    override suspend fun inbox(args: JsonObject): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        return inboxJson(args, timedOut = false, waitedMs = 0)
    }

    override suspend fun waitInbox(args: JsonObject): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        val waitSeconds = ((args["wait_seconds"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.content?.toIntOrNull() ?: 25).coerceIn(1, 55)
        val kind = (args["kind"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        val started = System.currentTimeMillis()
        val deadline = started + waitSeconds * 1000L
        // Long-poll: wake the watcher the moment a request lands instead of
        // making it poll on a timer. Short sleeps keep this simple and cheap;
        // the store is in-memory.
        DirectWebhook.waitingStarted()
        try {
        while (true) {
            if (app.directInbox.pending(kind, false, 1).isNotEmpty()) {
                return inboxJson(args, timedOut = false, waitedMs = System.currentTimeMillis() - started)
            }
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) {
                return inboxJson(args, timedOut = true, waitedMs = System.currentTimeMillis() - started)
            }
            delay(minOf(250L, remaining))
        }
        } finally { DirectWebhook.waitingEnded() }
    }

    override suspend fun webhookSet(args: JsonObject): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        val url = (args["url"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?: throw RemoteToolError("direct_webhook_set needs an https url.")
        val secret = (args["secret"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        val dir = java.io.File(app.filesDir, "direct-chat")
        DirectWebhook.register(dir, url, secret)?.let { throw RemoteToolError(it) }
        return buildJsonObject {
            put("ok", true); put("webhook_registered", true); put("webhook_url", url.trim())
            put("signed", !secret.isNullOrBlank())
            put("note", "New Direct Chat messages will be POSTed to this endpoint; answer with direct_reply.")
        }
    }

    override suspend fun webhookClear(): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        DirectWebhook.clear(java.io.File(app.filesDir, "direct-chat"))
        return buildJsonObject { put("ok", true); put("webhook_registered", false) }
    }

    private fun inboxJson(args: JsonObject, timedOut: Boolean, waitedMs: Long): JsonObject {
        val store = app.directInbox
        val limit = (args["limit"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 20
        val kind = (args["kind"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        val includeAnswered = (args["include_answered"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
        val entries = store.pending(kind, includeAnswered, limit)
        return buildJsonObject {
            put("ok", true)
            put("pending", store.pendingCount())
            put("timed_out", timedOut)
            put("waited_ms", waitedMs)
            put("entries", kotlinx.serialization.json.buildJsonArray {
                entries.forEach { e ->
                    add(buildJsonObject {
                        put("id", e.id); put("kind", e.kind); put("text", e.text)
                        e.conversationId?.let { put("conversation_id", it) }
                        e.payload?.let { put("payload", it) }
                        put("created_at", e.createdAt)
                        put("answered", e.answered)
                        e.reply?.let { put("reply", it) }
                    })
                }
            })
        }
    }

    override suspend fun reply(args: JsonObject): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        val id = (args["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?: throw RemoteToolError("direct_reply needs the inbox entry id.")
        val text = (args["text"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?: throw RemoteToolError("direct_reply needs reply text.")
        val store = app.directInbox
        val entry = store.get(id)
            ?: throw RemoteToolError("Unknown inbox id: $id. Read direct_inbox first.")
        if (entry.answered) {
            return buildJsonObject {
                put("ok", true); put("id", entry.id); put("kind", entry.kind)
                put("already_answered", true); put("pending", store.pendingCount())
            }
        }
        // Chat replies land in the conversation as the desk turn's outcome; the store
        // change reloads the chat UI. A cancelled turn (note set) refuses the reply.
        val convId = entry.conversationId
        if (entry.kind == DirectChatStore.KIND_CHAT && convId != null) {
            val turn = app.conversations.turns(convId).firstOrNull { it.runId == id }
            if (turn?.note != null) {
                store.answer(id, text)
                throw RemoteToolError("cancelled: the user cancelled this message; do not retry.")
            }
            if (turn != null) {
                app.conversations.updateTurn(convId, id) { it.copy(outcome = text) }
            } else {
                app.conversations.append(convId, com.wangzan101.mika.core.agent.Turn(
                    entry.text, text, com.wangzan101.mika.core.agent.DeskTurn.STATUS,
                    runId = id, atMs = entry.createdAt,
                ))
            }
        }
        val updated = store.answer(id, text) ?: entry
        return buildJsonObject {
            put("ok", true); put("id", updated.id); put("kind", updated.kind)
            put("pending", store.pendingCount())
        }
    }

    companion object {
        const val MODE_BACKGROUND = "background"
        const val MODE_MAIN = "main"
        private const val TAG = "DirectControl"
        private const val SHELL_WAIT_MS = 20_000L
        private const val A11Y_WAIT_MS = 15_000L
        private const val IDLE_TIMEOUT_MS = 5 * 60_000L
        private const val IDLE_CHECK_MS = 30_000L
    }
}
