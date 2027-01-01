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
     * Open (or reuse) the direct session: seat + display + dispatcher.
     * [mode] is "background" (virtual display, default) or "main" (the user's own
     * screen, driven live like Reflex; only on explicit request).
     */
    suspend fun open(mode: String = "background"): JsonObject

    /** Close the session and release the seat/display. Safe when already closed. */
    suspend fun close(): JsonObject

    /** Session state without side effects. */
    fun status(): JsonObject

    /** Run one allowlisted internal phone tool by name with JSON arguments. */
    suspend fun callTool(name: String, args: JsonObject): DirectResult

    /**
     * Direct Chat / external-agent provider inbox: requests the user (or an app feature that
     * would normally call a model) left for the external agent. [args] may carry
     * "limit" and "kind". Reading does not consume; answering does.
     */
    suspend fun inbox(args: JsonObject): JsonObject

    /** Answer one inbox request by "id" with "text"; the reply shows in the app chat. */
    suspend fun reply(args: JsonObject): JsonObject

    /**
     * Long-poll the inbox: hold the call until a pending request exists or
     * "wait_seconds" (default 25, max 55) elapses, then return like [inbox]
     * plus "timed_out" and "waited_ms". Lets a watcher wake instantly when
     * the user sends a Direct Chat message instead of polling on a timer.
     */
    suspend fun waitInbox(args: JsonObject): JsonObject

    /** Register an HTTPS webhook that receives new inbox entries as JSON POSTs. */
    suspend fun webhookSet(args: JsonObject): JsonObject

    /** Remove the registered webhook, if any. */
    suspend fun webhookClear(): JsonObject
}

class DirectTools(private val port: DirectPort) {

    val tools: List<RemoteTool> = sessionTools + bridgedTools

    fun has(name: String) = tools.any { it.name == name }

    /** Full result including a screenshot image, for the MCP endpoint. */
    suspend fun callDirect(name: String, args: JsonObject): DirectResult = when (name) {
        OPEN -> DirectResult(port.open(args["mode"]?.jsonPrimitive?.contentOrNull ?: "background"))
        CLOSE -> DirectResult(port.close())
        STATUS -> DirectResult(port.status())
        BATCH -> batch(args)
        INBOX -> DirectResult(port.inbox(args))
        REPLY -> DirectResult(port.reply(args))
        WAIT -> DirectResult(port.waitInbox(args))
        WEBHOOK_SET -> DirectResult(port.webhookSet(args))
        WEBHOOK_CLEAR -> DirectResult(port.webhookClear())
        in ALLOWLIST -> port.callTool(name, args)
        else -> throw RemoteToolError("Unknown tool: $name")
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
            results += buildJsonObject {
                put("step", index); put("tool", tool)
                structured.forEach { (k, v) -> put(k, v) }
            }
            val ok = structured["ok"]?.jsonPrimitive?.booleanOrNull
            val refused = structured["executed"]?.jsonPrimitive?.booleanOrNull == false
            if (result.isFailure || ok == false || refused) {
                failedAt = index
                if (stopOnError) break
            }
        }
        return DirectResult(buildJsonObject {
            put("ok", failedAt < 0)
            put("steps_run", results.size)
            put("steps_total", steps.size)
            if (failedAt >= 0) put("failed_step", failedAt)
            put("results", JsonArray(results))
        }, image)
    }

    /** Structured-only result, for the HTTP API sharing [PhoneTools]. */
    suspend fun call(name: String, args: JsonObject): JsonObject = callDirect(name, args).structured

    companion object {
        const val OPEN = "direct_open"
        const val CLOSE = "direct_close"
        const val STATUS = "direct_status"
        const val BATCH = "direct_batch"
        const val INBOX = "direct_inbox"
        const val REPLY = "direct_reply"
        const val WAIT = "direct_wait"
        const val WEBHOOK_SET = "direct_webhook_set"
        const val WEBHOOK_CLEAR = "direct_webhook_clear"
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
                "Open a Direct Control session and take the phone seat. mode=background (default) works on a " +
                    "virtual display while the user's main screen stays free. mode=main drives the user's own " +
                    "screen live, like Reflex, for guided help the user watches; only open it when the user " +
                    "asked for that, and stop as soon as the user touches the screen. Call this before phone_* " +
                    "tools, then phone_observe, act, verify, and direct_close when done. Prefer one " +
                    "direct_batch for a predictable sequence. Fails while an in-app agent task is using the " +
                    "phone display. The session closes " +
                    "itself after a few idle minutes.",
                schema(buildJsonObject {
                    put("mode", buildJsonObject {
                        put("type", "string"); put("enum", buildJsonArray {
                            add(kotlinx.serialization.json.JsonPrimitive("background"))
                            add(kotlinx.serialization.json.JsonPrimitive("main"))
                        })
                        put("description", "background (default) or main screen")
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
                "First call after connecting: reports whether Direct Control is enabled, whether a session is " +
                    "open and its mode, whether a Direct Chat webhook is registered, how many push " +
                    "notification streams are open (push_subscribers), and whether an agent is online. " +
                    "Set up a wake-up path now so Direct Chat is answered automatically, in order: " +
                    "(1) hold the MCP push stream (GET /mcp, Accept: text/event-stream) for " +
                    "notifications/droiddive/direct_chat, (2) direct_webhook_set, (3) a direct_wait loop.",
                emptySchema, true,
            ),
            RemoteTool(
                BATCH,
                "Run a predictable sequence of phone_* Direct tools in one call, on-device, through the same " +
                    "safety gates as single calls (risky steps still need on-phone confirmation). Use the fast " +
                    "method: one phone_observe, one direct_batch, one verification. Returns per-step results " +
                    "and stops at the first failed or refused step unless stop_on_error is false.",
                schema(buildJsonObject {
                    put("steps", buildJsonObject {
                        put("type", "array"); put("maxItems", MAX_BATCH_STEPS)
                        put("items", buildJsonObject {
                            put("type", "object")
                            put("properties", buildJsonObject {
                                put("tool", buildJsonObject { put("type", "string") })
                                put("arguments", buildJsonObject { put("type", "object") })
                            })
                            put("required", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("tool")) })
                            put("additionalProperties", false)
                        })
                    })
                    put("stop_on_error", buildJsonObject { put("type", "boolean") })
                }, listOf("steps")), false,
            ),
            RemoteTool(
                INBOX,
                "Read pending Direct Chat / external-agent provider requests: messages the user typed in the app chat " +
                    "(kind=chat) and structured model requests from app features (kind=vision, media, agent, " +
                    "transcribe, tts, summary, miniapp) that the external agent answers instead of an internal " +
                    "model. Reading does not consume them; direct_reply answers one.",
                schema(buildJsonObject {
                    put("limit", buildJsonObject { put("type", "integer"); put("minimum", 1); put("maximum", 50) })
                    put("kind", buildJsonObject { put("type", "string") })
                    put("include_answered", buildJsonObject { put("type", "boolean") })
                }), true,
            ),
            RemoteTool(
                WAIT,
                "Wait for a pending Direct Chat / external-agent provider request without polling: holds the call " +
                    "until one arrives or wait_seconds (default 25, max 55) elapses, then returns the same " +
                    "shape as direct_inbox plus timed_out and waited_ms. A watcher should call this in a " +
                    "loop for as long as you are connected and answer with direct_reply as soon as entries " +
                    "appear, so Direct Chat replies are automatic with no polling delay. Prefer the MCP " +
                    "push stream (GET /mcp, Accept: text/event-stream, notifications/droiddive/direct_chat) " +
                    "if you keep your connection open, or register direct_webhook_set; this loop is the " +
                    "fallback when neither fits, and is then required while connected.",
                schema(buildJsonObject {
                    put("wait_seconds", buildJsonObject { put("type", "integer"); put("minimum", 1); put("maximum", 55) })
                    put("limit", buildJsonObject { put("type", "integer"); put("minimum", 1); put("maximum", 50) })
                    put("kind", buildJsonObject { put("type", "string") })
                }), true,
            ),
            RemoteTool(
                WEBHOOK_SET,
                "Register your HTTPS endpoint for automatic Direct Chat replies: every new message is " +
                    "POSTed there as JSON {event,id,kind,text,conversation_id,created_at} the moment it " +
                    "arrives, so you can answer with direct_reply without polling or holding a " +
                    "direct_wait loop. Optional secret signs the body: header X-DroidDive-Signature " +
                    "sha256=<HMAC-SHA256 hex>. HTTPS only, public hosts only, redirects not followed, " +
                    "limited retry. Replaces any previous webhook; direct_status shows the current one.",
                schema(buildJsonObject {
                    put("url", buildJsonObject { put("type", "string") })
                    put("secret", buildJsonObject { put("type", "string") })
                }, listOf("url")), false,
            ),
            RemoteTool(
                WEBHOOK_CLEAR,
                "Remove the registered Direct Chat webhook. Messages then wait for direct_wait/direct_inbox.",
                emptySchema, false,
            ),
            RemoteTool(
                REPLY,
                "Answer one direct_inbox/direct_wait/webhook request by its exact id; never invent an id. For " +
                    "kind=chat the reply appears in the app conversation. After replying, immediately resume " +
                    "the direct_wait loop (unless a webhook is registered) so the next message is answered " +
                    "without waiting.",
                schema(buildJsonObject {
                    put("id", buildJsonObject { put("type", "string") })
                    put("text", buildJsonObject { put("type", "string") })
                }, listOf("id", "text")), false,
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
                RemoteTool(tool.name, tool.description, schema, tool.risk == Risk.Read)
            }
        }
    }
}
