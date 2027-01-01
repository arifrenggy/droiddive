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
import com.wangzan101.mika.voice.ExternalVoiceSession
import com.wangzan101.mika.voice.VoiceCommandQueue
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    @Volatile private var privacyMode = false
    @Volatile private var ocrTargets: List<Triple<String, Int, Int>> = emptyList()
    private val refusals = ArrayDeque<JsonObject>()
    private val recentCalls = ArrayDeque<JsonObject>()
    private var futureTapJob: Job? = null
    private val screenshotTimes = ArrayDeque<Long>()
    private var idleJob: Job? = null

    override val enabled: Boolean get() = settings.enabled.value

    override fun status(): JsonObject = buildJsonObject {
        put("ok", true)
        put("direct_control_enabled", enabled)
        put("default_mode", MODE_MAIN)
        put("background_allowed", settings.backgroundAllowed.value)
        put("background_needs", "user permission in app + phone helper (wireless debugging)")
        put("main_needs", "accessibility only")
        put("recent_calls", JsonArray(recentCalls.toList()))
        put("session_open", session != null)
        put("privacy_mode", privacyMode)
        put("screenshot_quota_per_10min", SCREENSHOT_QUOTA)
        put("screenshots_used_10min", screenshotTimes.count { System.currentTimeMillis() - it < QUOTA_WINDOW_MS })
        put("recent_refusals", JsonArray(refusals.toList()))
        ExternalVoiceSession.statusJson().forEach { (k, v) -> put(k, v) }
        session?.let {
            put("mode", it.mode)
            put("display_id", it.display?.current?.displayId ?: if (it.mode == MODE_MAIN) 0 else -1)
            put("idle_timeout_ms", IDLE_TIMEOUT_MS)
            put("last_used_ms_ago", System.currentTimeMillis() - it.lastUsedAt)
        }
    }

    override suspend fun nextVoiceCommand(waitSeconds: Int): JsonObject {
        val deadline = System.currentTimeMillis() + waitSeconds * 1000L
        while (true) {
            VoiceCommandQueue.nextQueued()?.let { cmd ->
                return buildJsonObject {
                    put("ok", true)
                    put("command", buildJsonObject { put("id", cmd.id); put("text", cmd.text); put("at", cmd.at) })
                }
            }
            if (System.currentTimeMillis() >= deadline) break
            delay(250)
        }
        return buildJsonObject { put("ok", true); put("command", kotlinx.serialization.json.JsonNull) }
    }

    override fun finishVoiceCommand(id: String, ok: Boolean, note: String): JsonObject {
        VoiceCommandQueue.finish(id, ok, note)
        return buildJsonObject { put("ok", true) }
    }

    override suspend fun nextVoiceTurn(waitSeconds: Int): JsonObject =
        ExternalVoiceSession.nextTurn(waitSeconds)

    override fun replyVoiceTurn(turnId: String?, text: String): JsonObject =
        ExternalVoiceSession.reply(turnId, text)

    override suspend fun open(mode: String): JsonObject {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone. Ask the user to enable it in DroidDive settings (Connect AI).")
        val wanted = if (mode == MODE_BACKGROUND) MODE_BACKGROUND else MODE_MAIN
        if (wanted == MODE_BACKGROUND && !settings.backgroundAllowed.value) {
            recordRefusal("direct_open", "background_not_allowed")
            throw RemoteToolError(
                "background_not_allowed: background tasks are not permitted. The main screen is the " +
                    "primary mode: call direct_open with mode=main (Accessibility only, no wireless " +
                    "debugging). Background mode works only after the user enables 'Izinkan task " +
                    "background' in DroidDive, which then also needs the phone helper."
            )
        }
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

    /** Called when the user turns the background-task permission off. */
    fun closeBackground() {
        scope.launch {
            lock.withLock { if (session?.mode == MODE_BACKGROUND) closeLocked("background permission turned off") }
        }
    }

    /** Called when the user turns the Direct Control switch off. */
    fun shutdown() {
        scope.launch { lock.withLock { closeLocked("switch turned off") } }
    }

    override fun say(text: String): JsonObject =
        session?.main?.say(text) ?: buildJsonObject { put("ok", false); put("error", "main_session_required"); put("message", "Open direct_open mode=main first.") }
    override fun annotate(label: String, x: Int, y: Int): JsonObject =
        session?.main?.annotate(label, x, y) ?: buildJsonObject { put("ok", false); put("error", "main_session_required") }
    override fun privacy(enabled: Boolean): JsonObject {
        privacyMode = enabled; audit("privacy_mode=$enabled")
        return buildJsonObject { put("ok", true); put("privacy_mode", privacyMode) }
    }
    override fun health(): JsonObject = buildJsonObject {
        put("ok", true)
        put("checks", buildJsonArray {
            fun check(name: String, ok: Boolean, hint: String) = add(buildJsonObject {
                put("name", name); put("ok", ok); if (!ok) put("hint", hint)
            })
            check("direct_control", enabled, "Ask the user to enable Direct Control in Connect AI.")
            check("accessibility", ScreenAccessibility.instance.value != null,
                "Ask the user to enable DroidDive in Android Accessibility settings.")
            check("background_permission", true, "")
            if (settings.backgroundAllowed.value) {
                check("phone_helper_background", PhoneServices.of(app).hub.shell.value != null,
                    "Background mode needs the helper: ask the user to open Phone control and finish wireless debugging pairing, or restart the helper.")
            } else {
                check("phone_helper_not_needed_main", true,
                    "Main-screen mode needs Accessibility only; helper/wireless debugging only for permitted background tasks.")
            }
            check("session", session != null, "Call direct_open first.")
            check("privacy_mode_off", !privacyMode, "Privacy Mode blocks screen reads; direct_privacy enabled=false.")
        })
        put("status", status())
    }

    override fun chime(kind: String): JsonObject {
        val tone = when (kind) {
            "error" -> android.media.ToneGenerator.TONE_PROP_NACK
            "attention" -> android.media.ToneGenerator.TONE_PROP_BEEP2
            else -> android.media.ToneGenerator.TONE_PROP_ACK
        }
        runCatching {
            val gen = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 60)
            gen.startTone(tone, 220)
            scope.launch { delay(400); runCatching { gen.release() } }
        }
        return buildJsonObject { put("ok", true); put("kind", kind) }
    }

    override fun futureTap(delayMs: Long, x: Int, y: Int): JsonObject {
        if (session == null) return buildJsonObject { put("ok", false); put("error", "session_required") }
        futureTapJob?.cancel()
        futureTapJob = scope.launch {
            delay(delayMs)
            runCatching {
                callTool("phone_tap", buildJsonObject { put("x", x.coerceIn(0, 999)); put("y", y.coerceIn(0, 999)) })
            }.onFailure { recordRefusal("direct_future_tap", it.message ?: "future_tap_failed") }
        }
        audit("future_tap delay_ms=$delayMs")
        return buildJsonObject { put("ok", true); put("delay_ms", delayMs); put("x", x); put("y", y) }
    }

    override suspend fun ocrTargets(): JsonObject {
        // callTool applies Privacy Mode + screenshot quota gates.
        val shot = callTool("phone_screenshot", JsonObject(emptyMap()))
        val png = shot.imagePng ?: return buildJsonObject { put("ok", false); put("error", "screenshot_unavailable") }
        val bmp = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size)
            ?: return buildJsonObject { put("ok", false); put("error", "screenshot_unavailable") }
        val lines = com.wangzan101.mika.cap.phone.a11y.PhoneOcr.read(bmp)
        ocrTargets = lines.map { line ->
            val cx = (line.bounds.getOrElse(0) { 0 } + line.bounds.getOrElse(2) { 0 }) / 2
            val cy = (line.bounds.getOrElse(1) { 0 } + line.bounds.getOrElse(3) { 0 }) / 2
            Triple(line.text, cx, cy)
        }
        return buildJsonObject {
            put("ok", true); put("count", lines.size)
            put("targets", buildJsonArray {
                lines.forEachIndexed { i, line -> add(buildJsonObject {
                    put("n", i + 1); put("text", line.text)
                    put("center", buildJsonObject { put("x", ocrTargets[i].second); put("y", ocrTargets[i].third) })
                    put("bounds", buildJsonArray { line.bounds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                }) }
            })
        }
    }

    override suspend fun tapTarget(n: Int): JsonObject {
        val target = ocrTargets.getOrNull(n - 1)
            ?: return buildJsonObject { put("ok", false); put("error", "target_not_found"); put("hint", "Call direct_ocr_targets first.") }
        val result = callTool("phone_tap", buildJsonObject { put("x", target.second); put("y", target.third) })
        return buildJsonObject {
            result.structured.forEach { (k, v) -> put(k, v) }
            put("target", n); put("text", target.first)
        }
    }

    /** Reflex Privacy Mode masking: hide personal data in screen text before it leaves. */
    private fun masked(name: String, result: DirectResult): DirectResult {
        if (!privacyMode || name !in MASKED_TOOLS) return result
        val text = result.structured.toString()
        var out = text
        out = out.replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[email redacted]")
        out = out.replace(Regex("\\b(?:\\+?62|0)8\\d{7,12}\\b"), "[phone redacted]")
        out = out.replace(Regex("\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{4}\\b"), "[card redacted]")
        out = out.replace(Regex("(?i)(otp|pin|kode|password|sandi)\\D{0,12}\\d{4,8}"), "[secret redacted]")
        val parsed = runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(out) as JsonObject
        }.getOrNull() ?: return result
        return DirectResult(buildJsonObject {
            parsed.forEach { (k, v) -> put(k, v) }
            put("privacy_masked", true)
        }, result.imagePng)
    }

    override fun clipboard(action: String, text: String?): JsonObject {
        val cm = app.getSystemService(android.content.ClipboardManager::class.java)
            ?: return buildJsonObject { put("ok", false); put("error", "clipboard_unavailable") }
        return when (action) {
            "set" -> {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("DroidDive", text ?: ""))
                audit("clipboard_set chars=${text?.length ?: 0}")
                buildJsonObject { put("ok", true); put("action", "set"); put("chars", text?.length ?: 0) }
            }
            else -> {
                if (privacyMode) return buildJsonObject {
                    put("ok", false); put("error", "privacy_mode")
                    put("message", "Clipboard reading is blocked while Privacy Mode is on.")
                }
                val value = cm.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
                buildJsonObject { put("ok", true); put("action", "get"); put("text", value.take(4000)) }
            }
        }
    }

    override fun panel(action: String, title: String?, body: String?): JsonObject =
        session?.main?.panel(action, title ?: "", body ?: "")
            ?: buildJsonObject {
                put("ok", false); put("error", "main_session_required")
                put("message", "Open direct_open mode=main first; the panel shows on the main screen.")
            }

    override fun files(action: String, path: String?): JsonObject {
        val roots = listOf(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS),
        )
        val target = if (path.isNullOrBlank()) roots[0] else {
            val f = java.io.File(path)
            if (f.isAbsolute) f else java.io.File(roots[0], path)
        }
        val canon = runCatching { target.canonicalFile }.getOrNull()
            ?: return buildJsonObject { put("ok", false); put("error", "path_invalid") }
        val allowed = roots.any { root ->
            val rc = runCatching { root.canonicalFile }.getOrNull()
            rc != null && (canon == rc || canon.path.startsWith(rc.path + java.io.File.separator))
        }
        if (!allowed) return buildJsonObject {
            put("ok", false); put("error", "path_not_allowed")
            put("message", "Only public Download and Documents folders are readable.")
        }
        if (!canon.exists()) return buildJsonObject {
            put("ok", false); put("error", "not_found"); put("path", canon.path)
            put("hint", "Check the path, or storage permission on the phone.")
        }
        return when (action) {
            "read" -> {
                if (!canon.isFile) return buildJsonObject { put("ok", false); put("error", "not_a_file") }
                if (canon.length() > 64_000) return buildJsonObject {
                    put("ok", false); put("error", "file_too_large"); put("bytes", canon.length())
                }
                val text = runCatching { canon.readText() }.getOrElse {
                    return buildJsonObject { put("ok", false); put("error", "read_failed"); put("message", it.message ?: "") }
                }
                audit("files_read path=${canon.name}")
                buildJsonObject {
                    put("ok", true); put("path", canon.path); put("bytes", canon.length())
                    put("text", text.take(16000))
                }
            }
            else -> buildJsonObject {
                put("ok", true); put("path", canon.path)
                put("entries", buildJsonArray {
                    (canon.listFiles()?.sortedBy { it.name } ?: emptyList()).take(100).forEach { f ->
                        add(buildJsonObject {
                            put("name", f.name); put("path", f.path)
                            put("dir", f.isDirectory); put("bytes", if (f.isFile) f.length() else 0)
                        })
                    }
                })
            }
        }
    }

    private fun routesFile() = java.io.File(app.filesDir, "direct-routes.json")
    private fun loadRoutes(): MutableMap<String, JsonArray> = runCatching {
        val obj = kotlinx.serialization.json.Json.parseToJsonElement(routesFile().readText()).jsonObject
        obj.mapValues { it.value as JsonArray }.toMutableMap()
    }.getOrElse { mutableMapOf() }
    private fun saveRoutes(routes: Map<String, JsonArray>) {
        routesFile().writeText(buildJsonObject { routes.forEach { (k, v) -> put(k, v) } }.toString())
    }

    override suspend fun route(action: String, name: String, steps: JsonArray?): JsonObject {
        val routes = loadRoutes()
        return when (action) {
            "list" -> buildJsonObject {
                put("ok", true)
                put("routes", buildJsonArray { routes.keys.sorted().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            }
            "get" -> buildJsonObject {
                put("ok", routes[name] != null); routes[name]?.let { put("steps", it) }
            }
            "remember" -> {
                if (name.isBlank() || steps == null || steps.isEmpty())
                    return buildJsonObject { put("ok", false); put("error", "route_needs_name_and_steps") }
                val allowed = steps.all { step ->
                    (step as? JsonObject)?.get("tool")?.jsonPrimitive?.contentOrNull in
                        com.wangzan101.mika.core.remote.DirectTools.ALLOWLIST
                }
                if (!allowed) return buildJsonObject { put("ok", false); put("error", "route_step_not_allowed") }
                routes[name] = steps; saveRoutes(routes); audit("route_remember name=$name")
                buildJsonObject { put("ok", true); put("name", name); put("steps", steps.size) }
            }
            "forget" -> {
                val removed = routes.remove(name) != null
                if (removed) saveRoutes(routes)
                buildJsonObject { put("ok", removed); put("name", name) }
            }
            else -> buildJsonObject { put("ok", false); put("error", "route_action_unknown") }
        }
    }

    private fun recordRefusal(tool: String, error: String) {
        val code = error.substringBefore(':').trim().ifBlank { "error" }
        val hint = when (code) {
            "privacy_mode" -> "Privacy Mode is on; ask the user, then direct_privacy enabled=false."
            "screenshot_quota" -> "Use phone_observe text instead of screenshots."
            "app_in_use_by_user" -> "The user is using that app; do not seize it, ask or wait."
            "user_took_over" -> "Close, ask the user, then reopen main mode explicitly."
            "confirmation_required" -> "Risky step needs on-phone confirmation; it cannot be approved via MCP."
            "phone_unavailable" -> "Main mode needs Accessibility only; background mode needs the helper in Phone control."
            "background_not_allowed" -> "Use mode=main, or ask the user to enable Izinkan task background in DroidDive."
            else -> "Call direct_health for the checklist."
        }
        synchronized(refusals) {
            refusals.addLast(buildJsonObject {
                put("at", System.currentTimeMillis()); put("tool", tool); put("code", code); put("hint", hint)
            })
            while (refusals.size > 10) refusals.removeFirst()
        }
        audit("refusal tool=$tool code=$code")
    }

    private fun audit(event: String) {
        runCatching {
            val f = java.io.File(app.filesDir, "direct-audit.log")
            f.appendText("${System.currentTimeMillis()} $event\n")
            if (f.length() > 256_000) f.writeText(f.readLines().takeLast(500).joinToString("\n") + "\n")
        }
    }
    private fun gateVisual(name: String) {
        if (privacyMode && name in VISUAL_TOOLS)
            throw RemoteToolError("privacy_mode: Privacy Mode is on; $name is blocked. Ask the user, then direct_privacy enabled=false.")
        if (name == "phone_screenshot") {
            val now = System.currentTimeMillis()
            while (screenshotTimes.isNotEmpty() && now - screenshotTimes.first() >= QUOTA_WINDOW_MS) screenshotTimes.removeFirst()
            if (screenshotTimes.size >= SCREENSHOT_QUOTA) {
                audit("screenshot_quota_exceeded")
                throw RemoteToolError("screenshot_quota: $SCREENSHOT_QUOTA screenshots per 10 minutes reached. Use phone_observe text instead.")
            }
            screenshotTimes.addLast(now); audit("screenshot mode=${session?.mode ?: "none"}")
        }
    }

    override suspend fun callTool(name: String, args: JsonObject): DirectResult {
        if (!enabled) throw RemoteToolError("Direct Control is off on the phone.")
        synchronized(recentCalls) {
            recentCalls.addLast(buildJsonObject {
                put("at", System.currentTimeMillis()); put("tool", name)
                put("mode", session?.mode ?: MODE_MAIN)
            })
            while (recentCalls.size > 20) recentCalls.removeFirst()
        }
        try { gateVisual(name) } catch (e: RemoteToolError) { recordRefusal(name, e.message ?: ""); throw e }
        val s = lock.withLock {
            session ?: run {
                buildMainSession().also { session = it; scheduleIdleClose() }
            }
        }
        s.lastUsedAt = System.currentTimeMillis()
        if (s.mode == MODE_MAIN) {
            val driver = s.main ?: throw RemoteToolError("main_screen_unavailable: main session has no driver.")
            val result = try { driver.callTool(name, args) } catch (e: RemoteToolError) {
                recordRefusal(name, e.message ?: ""); throw e
            }
            s.lastUsedAt = System.currentTimeMillis()
            return masked(name, result)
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
            is ActionOutcome.Ran -> masked(name, DirectResult(
                outcome.content,
                outcome.exec.image ?: outcome.exec.frame,
            ))
            is ActionOutcome.Refused -> { recordRefusal(name, outcome.code); DirectResult(buildJsonObject {
                outcome.content.forEach { (k, v) -> put(k, v) }
                put("executed", false)
                put("refusal_code", outcome.code)
            }) }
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
        privacyMode = false
        futureTapJob?.cancel(); futureTapJob = null
        ocrTargets = emptyList()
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
                checkOtherTasks = false,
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
                visionEnabled = true,
                stableRefs = true, inlineScreen = true, adaptiveVision = true,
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

    companion object {
        const val MODE_BACKGROUND = "background"
        const val MODE_MAIN = "main"
        private const val TAG = "DirectControl"
        private const val SHELL_WAIT_MS = 20_000L
        private const val A11Y_WAIT_MS = 15_000L
        private const val IDLE_TIMEOUT_MS = 5 * 60_000L
        private const val IDLE_CHECK_MS = 30_000L
        private const val SCREENSHOT_QUOTA = 20
        private const val QUOTA_WINDOW_MS = 10 * 60_000L
        private val VISUAL_TOOLS = setOf("phone_screenshot")
        private val MASKED_TOOLS = setOf("phone_observe", "phone_list_elements", "phone_extract", "phone_collect", "phone_query", "phone_find")
    }
}
