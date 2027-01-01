package com.wangzan101.mika.core.remote

import com.wangzan101.mika.core.cap.phone.PhoneGroup
import com.wangzan101.mika.core.tool.Risk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * DroidDive Direct Control: an external agent drives the phone
 * directly through MCP, with no internal model in the loop. The internal phone tools are
 * bridged with their original names, descriptions and JSON Schemas, and executed through
 * the same dispatcher/executor a Mika task uses, so safety gates, pacing and the
 * forbidden-apps list still apply.
 *
 * Only the phase-2 allowlist below is exposed. Brain-role tools (spawn_agent, ask_user,
 * hand_to_user, end_not_done, do_each), vision-model tools (phone_describe,
 * phone_find_visually), file-sharing tools and root_run_command are deliberately absent.
 */

/** One direct tool result: structured JSON plus an optional PNG screenshot. */
class DirectResult(val structured: JsonObject, val imagePng: ByteArray? = null)

/**
 * The app-side direct session. Implemented in the app module, where the virtual display,
 * shell helper and settings live. All methods must be safe to call when no session is
 * open; [callTool] auto-opens a session so a client can start with any phone tool.
 */
interface DirectPort {
    /** The user-facing Direct Control switch. When off, no direct tools are listed. */
    val enabled: Boolean

    /**
     * Open (or reuse) the direct session. [mode] is "main" (the user's own screen,
     * driven live like Reflex, Accessibility only, the default) or "background"
     * (virtual display; only when the user enabled the background-task permission
     * in the app, and it additionally needs the phone helper).
     */
    suspend fun open(mode: String = "main"): JsonObject

    /** Close the session and release the seat/display. Safe when already closed. */
    suspend fun close(): JsonObject

    /** Session state without side effects. */
    fun status(): JsonObject

    /** Run one allowlisted internal phone tool by name with JSON arguments. */
    suspend fun callTool(name: String, args: JsonObject): DirectResult

    /** Next queued voice command (long-poll up to waitSeconds), or empty. */
    suspend fun nextVoiceCommand(waitSeconds: Int): JsonObject =
        buildJsonObject { put("ok", true); put("command", kotlinx.serialization.json.JsonNull) }
    fun finishVoiceCommand(id: String, ok: Boolean, note: String): JsonObject =
        buildJsonObject { put("ok", true) }
    /**
     * Next user turn of the external-agent voice session (long-poll), or turn:null.
     * session_active=false means the user has not started that session on the phone.
     */
    suspend fun nextVoiceTurn(waitSeconds: Int): JsonObject =
        buildJsonObject {
            put("ok", true); put("session_active", false)
            put("turn", kotlinx.serialization.json.JsonNull)
        }
    /** Speak the agent's reply text on the phone (Android TTS) in that voice session. */
    fun replyVoiceTurn(turnId: String?, text: String): JsonObject =
        buildJsonObject { put("ok", false); put("error", "voice_session_inactive") }
    /** Subtitle pill on the main screen (Reflex/Freefall pattern). Main session only. */
    fun say(text: String): JsonObject = buildJsonObject { put("ok", false); put("error", "main_session_required") }
    /** Ink annotation label on the main screen. Main session only. */
    fun annotate(label: String, x: Int, y: Int): JsonObject = buildJsonObject { put("ok", false); put("error", "main_session_required") }
    /** Privacy Mode for this session: blocks screenshot and element reads. Auto-off on close. */
    fun privacy(enabled: Boolean): JsonObject = buildJsonObject { put("ok", true); put("privacy_mode", enabled) }
    /** Numbered OCR targets from the current screen (local ML Kit). */
    suspend fun ocrTargets(): JsonObject = buildJsonObject { put("ok", false); put("error", "ocr_unavailable") }
    /** Tap a numbered OCR target from the last direct_ocr_targets call. */
    suspend fun tapTarget(n: Int): JsonObject = buildJsonObject { put("ok", false); put("error", "ocr_unavailable") }
    /** Schedule a tap after delayMs (max 30s); cancelled when the session closes. */
    fun futureTap(delayMs: Long, x: Int, y: Int): JsonObject = buildJsonObject { put("ok", false); put("error", "future_tap_unavailable") }
    /** Route memory: remember/list/forget/run named step sequences. Save only with user consent. */
    suspend fun route(action: String, name: String, steps: JsonArray?): JsonObject =
        buildJsonObject { put("ok", false); put("error", "route_unavailable") }
    /** Health checklist + recent refusal diagnostics. */
    fun health(): JsonObject = status()
    /** Short audible chime: done, error or attention. */
    fun chime(kind: String): JsonObject = buildJsonObject { put("ok", true); put("kind", kind) }
    /** Clipboard read (action=get) or write (action=set), Reflex pattern. */
    fun clipboard(action: String, text: String?): JsonObject =
        buildJsonObject { put("ok", false); put("error", "clipboard_unavailable") }
    /** Floating info panel on the main screen (Reflex Study/Panel pattern, text only). */
    fun panel(action: String, title: String?, body: String?): JsonObject =
        buildJsonObject { put("ok", false); put("error", "main_session_required") }
    /** List or read a text file under public Download/Documents (read-only, capped). */
    fun files(action: String, path: String?): JsonObject =
        buildJsonObject { put("ok", false); put("error", "files_unavailable") }

}

class DirectTools(private val port: DirectPort) {

    val tools: List<RemoteTool> = sessionTools + bridgedTools

    fun has(name: String) = tools.any { it.name == name }

    /** Full result including a screenshot image, for the MCP endpoint. */
    suspend fun callDirect(name: String, args: JsonObject): DirectResult = when (name) {
        OPEN -> DirectResult(port.open(args["mode"]?.jsonPrimitive?.contentOrNull ?: "main"))
        CLOSE -> DirectResult(port.close())
        STATUS -> DirectResult(port.status())
        BATCH -> batch(args)
        COMMAND_WAIT -> DirectResult(port.nextVoiceCommand(
            (args["wait_seconds"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 25).coerceIn(0, 55)))
        SAY -> DirectResult(port.say(args["text"]?.jsonPrimitive?.contentOrNull ?: ""))
        ANNOTATE -> DirectResult(port.annotate(
            args["label"]?.jsonPrimitive?.contentOrNull ?: "",
            args["x"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 500,
            args["y"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 500))
        PRIVACY -> DirectResult(port.privacy(args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true))
        OCR_TARGETS -> DirectResult(port.ocrTargets())
        TAP_TARGET -> DirectResult(port.tapTarget(args["n"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: -1))
        FUTURE_TAP -> DirectResult(port.futureTap(
            (args["delay_ms"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 1000L).coerceIn(0, 30_000),
            args["x"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 500,
            args["y"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 500))
        FAST -> fast(args)
        ROUTE -> routeCall(args)
        HEALTH -> DirectResult(port.health())
        CHIME -> DirectResult(port.chime(args["kind"]?.jsonPrimitive?.contentOrNull ?: "done"))
        CLIPBOARD -> DirectResult(port.clipboard(
            args["action"]?.jsonPrimitive?.contentOrNull ?: "get",
            args["text"]?.jsonPrimitive?.contentOrNull))
        PANEL -> DirectResult(port.panel(
            args["action"]?.jsonPrimitive?.contentOrNull ?: "show",
            args["title"]?.jsonPrimitive?.contentOrNull,
            args["body"]?.jsonPrimitive?.contentOrNull))
        FILES -> DirectResult(port.files(
            args["action"]?.jsonPrimitive?.contentOrNull ?: "list",
            args["path"]?.jsonPrimitive?.contentOrNull))
        WAIT_TEXT -> waitText(args)
        VOICE_WAIT -> DirectResult(port.nextVoiceTurn(
            (args["wait_seconds"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 25).coerceIn(0, 55)))
        VOICE_REPLY -> DirectResult(port.replyVoiceTurn(
            args["turn_id"]?.jsonPrimitive?.contentOrNull,
            args["text"]?.jsonPrimitive?.contentOrNull ?: ""))
        COMMAND_DONE -> DirectResult(port.finishVoiceCommand(
            args["id"]?.jsonPrimitive?.contentOrNull ?: "",
            args["ok"]?.jsonPrimitive?.booleanOrNull ?: true,
            args["note"]?.jsonPrimitive?.contentOrNull ?: ""))
        in ALLOWLIST -> port.callTool(name, args)
        else -> throw RemoteToolError("Unknown tool: $name")
    }

    /** Reflex /wait_text + /watch: poll the screen until text appears or timeout. */
    private suspend fun waitText(args: JsonObject): DirectResult {
        val needle = args["text"]?.jsonPrimitive?.contentOrNull
            ?: throw RemoteToolError("direct_wait_text needs text.")
        val timeoutMs = ((args["timeout_seconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 15L)
            .coerceIn(1, 55)) * 1000
        val deadline = System.currentTimeMillis() + timeoutMs
        var polls = 0
        while (true) {
            polls++
            val shot = runCatching { port.callTool("phone_observe", JsonObject(emptyMap())).structured }
                .getOrNull()
            if (shot != null && shot.toString().contains(needle, ignoreCase = true)) {
                return DirectResult(buildJsonObject {
                    put("ok", true); put("found", true); put("text", needle); put("polls", polls)
                    shot["currentApp"]?.let { put("currentApp", it) }
                })
            }
            if (System.currentTimeMillis() >= deadline) break
            kotlinx.coroutines.delay(600)
        }
        return DirectResult(buildJsonObject {
            put("ok", false); put("found", false); put("error", "text_not_found")
            put("text", needle); put("polls", polls)
        })
    }

    /** Fast dispatch whitelist: one common action, no batch overhead. */
    private suspend fun fast(args: JsonObject): DirectResult {
        val action = args["action"]?.jsonPrimitive?.contentOrNull ?: ""
        return when (action) {
            "observe" -> port.callTool("phone_observe", JsonObject(emptyMap()))
            "home", "back", "recents", "notifications" ->
                port.callTool("phone_press_key", buildJsonObject { put("key", action) })
            "launch" -> {
                val pkg = args["package"]?.jsonPrimitive?.contentOrNull
                    ?: throw RemoteToolError("direct_fast launch needs a package.")
                port.callTool("phone_launch_app", buildJsonObject { put("package", pkg) })
            }
            else -> throw RemoteToolError("direct_fast action must be observe, home, back, recents, notifications or launch.")
        }
    }

    private suspend fun routeCall(args: JsonObject): DirectResult {
        val action = args["action"]?.jsonPrimitive?.contentOrNull ?: "list"
        val name = args["name"]?.jsonPrimitive?.contentOrNull ?: ""
        val steps = args["steps"] as? JsonArray
        if (action == "run") {
            val stored = port.route("get", name, null)
            val storedSteps = stored["steps"] as? JsonArray
                ?: return DirectResult(buildJsonObject { put("ok", false); put("error", "route_not_found"); put("name", name) })
            return batch(buildJsonObject { put("steps", storedSteps); put("stop_on_error", true) })
        }
        return DirectResult(port.route(action, name, steps))
    }

    /**
     * Run a predictable sequence of allowlisted phone tools in one MCP call, on-device,
     * through the exact same dispatcher/safety gate as single calls. Stops at the first
     * failed/refused step unless stop_on_error is false. Returns per-step results; the
     * last screenshot (if any step produced one) rides along as image content.
     */
    private suspend fun batch(args: JsonObject): DirectResult {
        val steps = (args["steps"] as? JsonArray)?.take(MAX_BATCH_STEPS)
            ?: throw RemoteToolError("direct_batch needs a \"steps\" array of {tool, arguments}.")
        if (steps.isEmpty()) throw RemoteToolError("direct_batch steps is empty.")
        val stopOnError = args["stop_on_error"]?.jsonPrimitive?.booleanOrNull ?: true
        val wantDiff = args["diff"]?.jsonPrimitive?.booleanOrNull ?: false
        val before = if (wantDiff) elementNames(runCatching { port.callTool("phone_observe", JsonObject(emptyMap())).structured }.getOrNull()) else emptySet()
        val results = mutableListOf<JsonObject>()
        var image: ByteArray? = null
        var failedAt = -1
        for ((index, element) in steps.withIndex()) {
            val step = element as? JsonObject
            val tool = step?.get("tool")?.jsonPrimitive?.contentOrNull
            val toolArgs = step?.get("arguments") as? JsonObject ?: JsonObject(emptyMap())
            if (tool == null || tool !in ALLOWLIST) {
                results += buildJsonObject {
                    put("step", index); put("tool", tool ?: ""); put("ok", false)
                    put("error", "tool_not_allowed_in_batch")
                }
                failedAt = index
                if (stopOnError) break else continue
            }
            val result = runCatching { port.callTool(tool, toolArgs) }
            result.onSuccess { if (it.imagePng != null) image = it.imagePng }
            val structured: JsonObject = result.fold(
                onSuccess = { it.structured },
                onFailure = { buildJsonObject { put("ok", false); put("error", it.message ?: "step_failed") } },
            )
            val expect = step?.get("expect") as? JsonObject
            val assertion = expect?.let { checkExpect(it, structured) }
            results += buildJsonObject {
                put("step", index); put("tool", tool)
                structured.forEach { (k, v) -> put(k, v) }
                assertion?.let { put("assertion", it) }
            }
            val ok = if (assertion != null && assertion["ok"]?.jsonPrimitive?.booleanOrNull == false) false
                else structured["ok"]?.jsonPrimitive?.booleanOrNull
            val refused = structured["executed"]?.jsonPrimitive?.booleanOrNull == false
            if (result.isFailure || ok == false || refused) {
                failedAt = index
                if (stopOnError) break
            }
        }
        val after = if (wantDiff) elementNames(runCatching { port.callTool("phone_observe", JsonObject(emptyMap())).structured }.getOrNull()) else emptySet()
        return DirectResult(buildJsonObject {
            put("ok", failedAt < 0)
            if (wantDiff) put("diff", buildJsonObject {
                put("added", buildJsonArray { (after - before).take(50).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                put("removed", buildJsonArray { (before - after).take(50).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            })
            put("steps_run", results.size)
            put("steps_total", steps.size)
            if (failedAt >= 0) put("failed_step", failedAt)
            put("results", JsonArray(results))
        }, image)
    }

    private fun elementNames(observe: JsonObject?): Set<String> {
        val elements = observe?.get("elements") as? JsonArray ?: return emptySet()
        return elements.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
            .filter { it.isNotBlank() }.toSet()
    }

    private fun checkExpect(expect: JsonObject, structured: JsonObject): JsonObject {
        val failures = mutableListOf<String>()
        expect["text_contains"]?.jsonPrimitive?.contentOrNull?.let { needle ->
            if (!structured.toString().contains(needle, ignoreCase = true)) failures += "text_contains:$needle"
        }
        expect["app"]?.jsonPrimitive?.contentOrNull?.let { app ->
            val current = structured["currentApp"]?.jsonPrimitive?.contentOrNull ?: ""
            if (current != app) failures += "app:$app!=$current"
        }
        expect["ok"]?.jsonPrimitive?.booleanOrNull?.let { wanted ->
            if ((structured["ok"]?.jsonPrimitive?.booleanOrNull ?: true) != wanted) failures += "ok:$wanted"
        }
        return buildJsonObject {
            put("ok", failures.isEmpty())
            if (failures.isNotEmpty()) put("failures", buildJsonArray { failures.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }
    }

    /** Structured-only result, for the HTTP API sharing [PhoneTools]. */
    suspend fun call(name: String, args: JsonObject): JsonObject = callDirect(name, args).structured

    companion object {
        const val OPEN = "direct_open"
        const val CLOSE = "direct_close"
        const val STATUS = "direct_status"
        const val BATCH = "direct_batch"
        const val COMMAND_WAIT = "direct_command_wait"
        const val COMMAND_DONE = "direct_command_done"
        const val VOICE_WAIT = "direct_voice_wait"
        const val VOICE_REPLY = "direct_voice_reply"
        const val SAY = "direct_say"
        const val ANNOTATE = "direct_annotate"
        const val PRIVACY = "direct_privacy"
        const val OCR_TARGETS = "direct_ocr_targets"
        const val TAP_TARGET = "direct_tap_target"
        const val FUTURE_TAP = "direct_future_tap"
        const val FAST = "direct_fast"
        const val ROUTE = "direct_route"
        const val HEALTH = "direct_health"
        const val CHIME = "direct_chime"
        const val CLIPBOARD = "direct_clipboard"
        const val PANEL = "direct_panel"
        const val FILES = "direct_files"
        const val WAIT_TEXT = "direct_wait_text"
        const val MAX_BATCH_STEPS = 30

        /** Phase-2 allowlist: core phone control on the background display. */
        val ALLOWLIST: Set<String> = setOf(
            // Read the background screen (structured elements with refs, screenshot)
            "phone_observe", "phone_list_elements", "phone_screenshot", "phone_diagnose",
            "phone_query", "phone_find", "phone_extract", "phone_collect",
            "phone_wait", "phone_event", "phone_dialog",
            // Act on it
            "phone_tap", "phone_scroll", "phone_swipe", "phone_type_text", "phone_clear_text",
            "phone_back", "phone_press_key", "phone_gesture", "phone_run", "phone_set_wheel",
            "phone_system_command",
            // Apps and links
            "phone_list_apps", "phone_launch_app", "phone_take_user_app",
            "phone_present_to_user", "phone_app_after_task",
            "phone_open_link", "phone_share_text",
        )

        private val emptySchema = buildJsonObject {
            put("type", "object"); put("properties", JsonObject(emptyMap()))
            put("required", buildJsonArray {}); put("additionalProperties", false)
        }

        private fun schema(properties: JsonObject, required: List<String> = emptyList()) = buildJsonObject {
            put("type", "object"); put("properties", properties)
            put("required", buildJsonArray { required.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put("additionalProperties", false)
        }

        private val sessionTools = listOf(
            RemoteTool(
                OPEN,
                "Open a Direct Control session. mode=main (default) drives the user's own screen live, like " +
                    "Reflex, and needs only Accessibility - no wireless debugging. mode=background works on a " +
                    "virtual display while the main screen stays free, but only when the user has enabled the " +
                    "background-task permission (Izinkan task background) in the app; without it the call is " +
                    "refused with background_not_allowed and you must use mode=main. Background mode additionally " +
                    "needs the phone helper (wireless debugging pairing). In main mode stop as soon as the user " +
                    "touches the screen. Call this before phone_* " +
                    "tools, then phone_observe, act, verify, and direct_close when done. Prefer one " +
                    "direct_batch for a predictable sequence. The session closes " +
                    "itself after a few idle minutes.",
                schema(buildJsonObject {
                    put("mode", buildJsonObject {
                        put("type", "string"); put("enum", buildJsonArray {
                            add(kotlinx.serialization.json.JsonPrimitive("background"))
                            add(kotlinx.serialization.json.JsonPrimitive("main"))
                        })
                        put("description", "main screen (default) or background (needs user background permission)")
                    })
                }), false,
            ),
            RemoteTool(
                CLOSE,
                "Close the Direct Control session and release the display and phone seat.",
                emptySchema, false,
            ),
            RemoteTool(
                STATUS,
                "First call after connecting: reports whether Direct Control is enabled and whether a " +
                    "session is open and its mode. Then direct_open, phone_observe, act, verify, direct_close.",
                emptySchema, true,
            ),
            RemoteTool(
                BATCH,
                "Run a predictable sequence of phone_* Direct tools in one call, on-device, through the same " +
                    "safety gates as single calls (risky steps still need on-phone confirmation). Use the fast " +
                    "method: one phone_observe, one direct_batch, one verification. Returns per-step results " +
                    "and stops at the first failed or refused step unless stop_on_error is false. A step may carry " +
                    "expect {text_contains, app, ok} asserted after it runs; diff:true adds an element-name " +
                    "diff of the screen before and after the batch.",
                schema(buildJsonObject {
                    put("steps", buildJsonObject {
                        put("type", "array"); put("maxItems", MAX_BATCH_STEPS)
                        put("items", buildJsonObject {
                            put("type", "object")
                            put("properties", buildJsonObject {
                                put("tool", buildJsonObject { put("type", "string") })
                                put("arguments", buildJsonObject { put("type", "object") })
                                put("expect", buildJsonObject { put("type", "object")
                                    put("description", "Assertion after the step: text_contains, app, ok") })
                            })
                            put("required", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("tool")) })
                            put("additionalProperties", false)
                        })
                    })
                    put("stop_on_error", buildJsonObject { put("type", "boolean") })
                    put("diff", buildJsonObject { put("type", "boolean")
                        put("description", "Include element-name diff before/after the batch") })
                }, listOf("steps")), false,
            ),
            RemoteTool(
                COMMAND_WAIT,
                "Wait for the user's next spoken command (press-to-talk in the app). Long-polls up to " +
                    "wait_seconds (max 55). Returns {command:{id,text}} or command:null. When you get a " +
                    "command, execute it with Direct Control phone_* tools, then report with direct_command_done. " +
                    "Keep this loop running to receive voice commands.",
                schema(buildJsonObject {
                    put("wait_seconds", buildJsonObject { put("type", "integer"); put("minimum", 0); put("maximum", 55) })
                }), true,
            ),
            RemoteTool(SAY,
                "Show a short subtitle pill on the user's main screen (status or guidance). Main-screen session only; auto-hides. Not a chat channel.",
                schema(buildJsonObject { put("text", buildJsonObject { put("type", "string") }) }, listOf("text")), false),
            RemoteTool(ANNOTATE,
                "Show a short ink label near normalized x/y (0-999) on the main screen to point without tapping. Main-screen session only; auto-hides.",
                schema(buildJsonObject {
                    put("label", buildJsonObject { put("type", "string") })
                    put("x", buildJsonObject { put("type", "integer") }); put("y", buildJsonObject { put("type", "integer") })
                }, listOf("label")), false),
            RemoteTool(PRIVACY,
                "Turn Privacy Mode on/off for this session. While on, screenshots are blocked and screen text is masked (emails, phone numbers, cards, OTP/PIN values) before it reaches you. Turns off automatically when the session closes.",
                schema(buildJsonObject { put("enabled", buildJsonObject { put("type", "boolean") }) }), false),
            RemoteTool(OCR_TARGETS,
                "Read the current screen with on-device OCR and return numbered text targets {n, text, center, bounds}. " +
                    "Use when the accessibility tree is sparse; then direct_tap_target n. Blocked by Privacy Mode and the screenshot quota.",
                emptySchema, true),
            RemoteTool(TAP_TARGET,
                "Tap numbered OCR target n from the last direct_ocr_targets call.",
                schema(buildJsonObject { put("n", buildJsonObject { put("type", "integer") }) }, listOf("n")), false),
            RemoteTool(FUTURE_TAP,
                "Schedule a tap at normalized x/y (0-999) after delay_ms (max 30000), e.g. to dismiss a splash screen. " +
                    "Cancelled automatically when the session closes or the user takes over the main screen.",
                schema(buildJsonObject {
                    put("delay_ms", buildJsonObject { put("type", "integer") })
                    put("x", buildJsonObject { put("type", "integer") }); put("y", buildJsonObject { put("type", "integer") })
                }, listOf("x", "y")), false),
            RemoteTool(FAST,
                "Fast dispatch whitelist for one common action without batch overhead: observe, home, back, recents, " +
                    "notifications, or launch (with package). Same safety gates as the phone_* tools.",
                schema(buildJsonObject {
                    put("action", buildJsonObject { put("type", "string") })
                    put("package", buildJsonObject { put("type", "string") })
                }, listOf("action")), false),
            RemoteTool(ROUTE,
                "Route memory: remember/list/forget/run a named sequence of phone_* steps. Only remember a route when the " +
                    "user explicitly agreed to save it. run executes the stored steps like direct_batch with the same safety gates.",
                schema(buildJsonObject {
                    put("action", buildJsonObject { put("type", "string") })
                    put("name", buildJsonObject { put("type", "string") })
                    put("steps", buildJsonObject { put("type", "array") })
                }, listOf("action")), false),
            RemoteTool(HEALTH,
                "Health checklist: Direct Control switch, session, accessibility, phone helper, privacy mode, screenshot " +
                    "quota, plus recent refusal diagnostics with hints. Call this when a tool fails unexpectedly.",
                emptySchema, true),
            RemoteTool(CHIME,
                "Play a short chime on the phone: done, error or attention. Use sparingly to signal completion.",
                schema(buildJsonObject { put("kind", buildJsonObject { put("type", "string") }) }), false),
            RemoteTool(
                VOICE_WAIT,
                "Wait for the user's next spoken turn in the external-agent voice session (Suara > Agen eksternal " +
                    "in the app; no OpenAI key needed). Long-polls up to wait_seconds (max 55). Returns " +
                    "{session_active, turn:{id,text}, history, memory} or turn:null on timeout. A turn may be a " +
                    "question or plain conversation, not only a phone command: answer EVERY turn automatically " +
                    "with direct_voice_reply while the session is active, without waiting for the user to tell you " +
                    "to check. Use Direct Control phone_* tools only when the turn needs a phone action, then " +
                    "speak the result. After replying, call direct_voice_wait again and keep this loop running " +
                    "until session_active is false.",
                schema(buildJsonObject {
                    put("wait_seconds", buildJsonObject { put("type", "integer"); put("minimum", 0); put("maximum", 55) })
                }), true,
            ),
            RemoteTool(
                VOICE_REPLY,
                "Speak your reply to the current voice-session turn on the phone with Android TTS (Bahasa " +
                    "Indonesia). Answer questions and conversation directly here; if you used Direct Control for " +
                    "a phone action, speak the outcome. Keep it short and spoken-style. Then immediately call " +
                    "direct_voice_wait again to keep the automatic loop going.",
                schema(buildJsonObject {
                    put("text", buildJsonObject { put("type", "string") })
                    put("turn_id", buildJsonObject { put("type", "string") })
                }, listOf("text")), false,
            ),
            RemoteTool(CLIPBOARD,
                "Read (action=get) or write (action=set, with text) the phone clipboard, like Reflex. " +
                    "Reading is blocked while Privacy Mode is on.",
                schema(buildJsonObject {
                    put("action", buildJsonObject { put("type", "string") })
                    put("text", buildJsonObject { put("type", "string") })
                }, listOf("action")), false),
            RemoteTool(PANEL,
                "Show (action=show, title+body) or hide (action=hide) a floating info panel on the user's main " +
                    "screen, like the Reflex Study/Panel output. Text only, click-through, stays until hidden or " +
                    "the session closes. Main-screen session only; use it to present an answer, steps or a summary " +
                    "the user can read while you work. Not a chat channel.",
                schema(buildJsonObject {
                    put("action", buildJsonObject { put("type", "string") })
                    put("title", buildJsonObject { put("type", "string") })
                    put("body", buildJsonObject { put("type", "string") })
                }, listOf("action")), false),
            RemoteTool(FILES,
                "Read-only files, like Reflex: action=list (optional path) or action=read (path) under the public " +
                    "Download and Documents folders only. Text files up to 64 KB. No writing or deleting; paths " +
                    "outside those folders are refused. May need storage permission on the phone.",
                schema(buildJsonObject {
                    put("action", buildJsonObject { put("type", "string") })
                    put("path", buildJsonObject { put("type", "string") })
                }, listOf("action")), true),
            RemoteTool(WAIT_TEXT,
                "Wait until text appears on the current screen (polls phone_observe), like Reflex wait_text/watch. " +
                    "timeout_seconds up to 55. Returns found:true, or ok:false text_not_found.",
                schema(buildJsonObject {
                    put("text", buildJsonObject { put("type", "string") })
                    put("timeout_seconds", buildJsonObject { put("type", "integer") })
                }, listOf("text")), true),
            RemoteTool(
                COMMAND_DONE,
                "Report a voice command finished (ok true/false, short note shown to the user).",
                schema(buildJsonObject {
                    put("id", buildJsonObject { put("type", "string") })
                    put("ok", buildJsonObject { put("type", "boolean") })
                    put("note", buildJsonObject { put("type", "string") })
                }, listOf("id")), false,
            ),
        )

        /**
         * The allowlisted internal tools with their original definitions. Generated from
         * the registry so names/descriptions/schemas can never drift from the internal ones.
         */
        private val bridgedTools: List<RemoteTool> by lazy {
            val json = Json { ignoreUnknownKeys = true }
            PhoneGroup.tools.filter { it.name in ALLOWLIST }.map { tool ->
                val schema = runCatching {
                    json.parseToJsonElement(tool.def.spec().parametersJsonSchema) as JsonObject
                }.getOrElse { emptySchema }
                // A broken prompt template must never take the whole MCP server
                // down (HTTP 500 on initialize): fall back to the tool name.
                val description = runCatching { tool.description }.getOrElse { tool.name }
                RemoteTool(tool.name, description, schema, tool.risk == Risk.Read)
            }
        }
    }
}
