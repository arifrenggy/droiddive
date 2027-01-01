package com.wangzan101.mika.core.mcp

import com.wangzan101.mika.core.model.takeWhole
import com.wangzan101.mika.core.remote.RemoteAccess
import com.wangzan101.mika.core.remote.HttpResponse
import com.wangzan101.mika.core.remote.HttpRequest
import com.wangzan101.mika.core.remote.PhoneTools
import com.wangzan101.mika.core.remote.ProtocolEndpoint
import com.wangzan101.mika.core.remote.RemoteToolError
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.util.Base64

/** MCP JSON-RPC over Streamable HTTP. POST answers a single JSON response (stateless, both protocol generations). Requests reaching here already passed RemoteAccess (token, origin, rate limit). */
class McpRpc(
    private val tools: McpTools,
    private val serverVersion: String,
    /** 每个过了门口、能读出来的请求:对方说自己是哪个客户端(没说时为空)。 */
    private val onRequest: (remote: java.net.InetAddress, clientName: String?) -> Unit = { _, _ -> },
) {
    fun handle(req: HttpRequest): HttpResponse {
        if (req.method != "POST") return transportError(405, "Only POST is supported on this endpoint", mapOf("Allow" to "POST"))
        val type = req.header("content-type")?.substringBefore(';')?.trim()?.lowercase()
        if (type != "application/json") return transportError(415, "Content-Type must be application/json")
        req.header("accept")?.lowercase()?.let { a ->
            if ("application/json" !in a && "*/*" !in a && "application/*" !in a && "text/event-stream" !in a) {
                return transportError(406, "Accept must include application/json")
            }
        }
        val msg = runCatching { json.parseToJsonElement(req.body.toString(Charsets.UTF_8)) }.getOrNull()
            ?: return error(400, null, PARSE_ERROR, "Parse error")
        if (msg is JsonArray) return error(400, null, INVALID_REQUEST, "Batches are not supported")
        if (msg !is JsonObject || (msg["jsonrpc"] as? JsonPrimitive)?.contentOrNull != "2.0") return error(400, null, INVALID_REQUEST, "Not a JSON-RPC 2.0 message")
        val method = (msg["method"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val id = msg["id"]
        // 客户端发来的回应(我们不发请求,不会有)和通知:收下,不回内容
        if (method == null) return if ("result" in msg || "error" in msg) HttpResponse.empty(202) else error(400, null, INVALID_REQUEST, "Missing method")
        if (id == null) {
            onRequest(req.remote, null)
            return HttpResponse.empty(202)
        }
        if (id !is JsonPrimitive || id is JsonNull || (!id.isString && id.content.toLongOrNull() == null && id.content.toDoubleOrNull() == null)) {
            return error(400, null, INVALID_REQUEST, "id must be a string or a number")
        }
        val params = when (val p = msg["params"]) {
            null, JsonNull -> JsonObject(emptyMap())
            is JsonObject -> p
            else -> return error(400, id, INVALID_PARAMS, "params must be an object")
        }
        val meta = params["_meta"] as? JsonObject
        val bodyVersion = (meta?.get(META_VERSION) as? JsonPrimitive)?.contentOrNull
        return if (bodyVersion != null && method != "initialize") modern(req, id, method, params, meta, bodyVersion)
        else legacy(req, id, method, params)
    }

    /** 新一代:版本、方法、工具名在头里各写一遍,和正文对不上就拒绝;不认的版本列出认的。 */
    private fun modern(req: HttpRequest, id: JsonElement, method: String, params: JsonObject, meta: JsonObject, version: String): HttpResponse {
        val headerVersion = req.header("mcp-protocol-version")
        if (headerVersion == null) return error(400, id, HEADER_MISMATCH, "Missing MCP-Protocol-Version header")
        if (headerVersion != version) return error(400, id, HEADER_MISMATCH,
            "Header mismatch: MCP-Protocol-Version '$headerVersion' does not match body '$version'")
        if (version !in MODERN_VERSIONS) return unsupported(id, version)
        val headerMethod = req.header("mcp-method") ?: return error(400, id, HEADER_MISMATCH, "Missing Mcp-Method header")
        if (headerMethod != method) return error(400, id, HEADER_MISMATCH, "Header mismatch: Mcp-Method '$headerMethod' does not match body '$method'")
        if (method == "tools/call") {
            val bodyName = (params["name"] as? JsonPrimitive)?.contentOrNull
            val headerName = req.header("mcp-name")?.let(::decodeHeader) ?: return error(400, id, HEADER_MISMATCH, "Missing Mcp-Name header")
            if (headerName != bodyName) return error(400, id, HEADER_MISMATCH, "Header mismatch: Mcp-Name does not match body")
        }
        if (meta[META_CAPABILITIES] !is JsonObject) return error(400, id, INVALID_PARAMS, "Missing $META_CAPABILITIES in _meta")
        val client = clientName(meta[META_CLIENT])
        onRequest(req.remote, client)
        val result = when (method) {
            "server/discover" -> buildJsonObject {
                putJsonArray("supportedVersions") { (MODERN_VERSIONS + LEGACY_VERSIONS).forEach { add(it) } }
                put("capabilities", capabilities())
                put("instructions", tools.instructions)
            }
            "ping" -> JsonObject(emptyMap())
            "tools/list" -> buildJsonObject { put("tools", tools.definitions()) }
            "tools/call" -> when (val r = callTool(params, client)) {
                is Call.Done -> r.result
                is Call.Bad -> return error(400, id, INVALID_PARAMS, r.message)
            }
            else -> return error(404, id, METHOD_NOT_FOUND, "Method not found: $method")
        }
        val complete = buildJsonObject {
            put("resultType", "complete")
            result.forEach { (k, v) -> put(k, v) }
            if (method in CACHEABLE) {
                put("ttlMs", LIST_TTL_MS)
                put("cacheScope", "private")
            }
            putJsonObject("_meta") { put(META_SERVER, serverInfo()) }
        }
        return ok(id, complete)
    }

    /** 老一代:先握手(选双方都认的版本),之后照常调用;不发会话编号。 */
    private fun legacy(req: HttpRequest, id: JsonElement, method: String, params: JsonObject): HttpResponse {
        val headerVersion = req.header("mcp-protocol-version")
        if (headerVersion != null && method != "initialize" && headerVersion !in LEGACY_VERSIONS) {
            // 头里写的是新一代的版本,正文却没带新一代必有的 _meta
            return if (headerVersion in MODERN_VERSIONS) error(400, id, INVALID_PARAMS, "Missing _meta.$META_VERSION")
            else unsupported(id, headerVersion)
        }
        val result = when (method) {
            "initialize" -> {
                onRequest(req.remote, clientName(params["clientInfo"]))
                val asked = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
                buildJsonObject {
                    put("protocolVersion", if (asked in LEGACY_VERSIONS) asked!! else LEGACY_VERSIONS.first())
                    put("capabilities", capabilities())
                    put("serverInfo", serverInfo())
                    put("instructions", tools.instructions)
                }
            }
            "ping" -> { onRequest(req.remote, null); JsonObject(emptyMap()) }
            "tools/list" -> { onRequest(req.remote, null); buildJsonObject { put("tools", tools.definitions()) } }
            "tools/call" -> {
                onRequest(req.remote, null)
                when (val r = callTool(params, null)) {
                    is Call.Done -> r.result
                    is Call.Bad -> return error(200, id, INVALID_PARAMS, r.message)
                }
            }
            else -> return error(200, id, METHOD_NOT_FOUND, "Method not found: $method")
        }
        return if (method == "initialize")
            HttpResponse.json(200, buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", result) }.toString(),
                mapOf("Mcp-Session-Id" to java.util.UUID.randomUUID().toString()))
        else ok(id, result)
    }

    private sealed interface Call {
        data class Done(val result: JsonObject) : Call
        data class Bad(val message: String) : Call
    }

    /** 工具名不认得、参数不是对象:协议错误。参数内容不对、任务找不到:工具执行出错(isError),交给对面的模型看着改。 */
    private fun callTool(params: JsonObject, client: String?): Call {
        val name = (params["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Call.Bad("params.name must be a string")
        if (!tools.has(name)) return Call.Bad("Unknown tool: $name")
        val args = when (val a = params["arguments"]) {
            null, JsonNull -> JsonObject(emptyMap())
            is JsonObject -> a
            else -> return Call.Bad("params.arguments must be an object")
        }
        val out = try {
            runBlocking { tools.call(name, args, client) }
        } catch (e: RemoteToolError) {
            return Call.Done(toolResult(McpToolOutput(null, e.message ?: "error"), isError = true))
        } catch (e: Exception) {
            return Call.Done(toolResult(McpToolOutput(null, "DroidDive could not do that: ${e.message ?: e::class.simpleName}"), isError = true))
        }
        return Call.Done(toolResult(out, isError = false))
    }

    private fun toolResult(out: McpToolOutput, isError: Boolean) = buildJsonObject {
        putJsonArray("content") {
            add(buildJsonObject { put("type", "text"); put("text", out.text) })
            out.image?.let { (mime, data) -> add(buildJsonObject { put("type", "image"); put("mimeType", mime); put("data", data) }) }
        }
        out.structured?.let { put("structuredContent", it) }
        put("isError", isError)
    }

    private fun capabilities() = buildJsonObject { putJsonObject("tools") { put("listChanged", false) } }
    private fun serverInfo() = buildJsonObject { put("name", "droiddive"); put("title", "DroidDive"); put("version", serverVersion) }

    private fun clientName(info: JsonElement?): String? =
        ((info as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull?.takeWhole(64)

    private fun unsupported(id: JsonElement?, requested: String) = HttpResponse.json(400, buildJsonObject {
        put("jsonrpc", "2.0")
        id?.let { put("id", it) }
        putJsonObject("error") {
            put("code", UNSUPPORTED_VERSION)
            put("message", "Unsupported protocol version")
            putJsonObject("data") {
                putJsonArray("supported") { (MODERN_VERSIONS + LEGACY_VERSIONS).forEach { add(it) } }
                put("requested", requested)
            }
        }
    }.toString())

    private fun ok(id: JsonElement, result: JsonObject) =
        HttpResponse.json(200, buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", result) }.toString())

    companion object {
        const val PATH = "/mcp"
        const val MODERN = "2026-07-28"
        val MODERN_VERSIONS = listOf(MODERN)
        /** 新的在前;握手时对方要的不认就给第一个。 */
        val LEGACY_VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26")

        /**
         * 新一代要求这些方法的完整结果带缓存提示(`ttlMs`、`cacheScope`),缺了客户端会拒收整个结果。
         * 工具列表要看这台手机接没接设备能力,不是人人一样,所以只许同一令牌复用(private),新鲜 5 分钟。
         */
        val CACHEABLE = setOf("server/discover", "tools/list")
        const val LIST_TTL_MS = 300_000L

        const val PARSE_ERROR = -32700
        const val INVALID_REQUEST = -32600
        const val METHOD_NOT_FOUND = -32601
        const val INVALID_PARAMS = -32602
        const val HEADER_MISMATCH = -32020
        const val UNSUPPORTED_VERSION = -32022

        const val META_VERSION = "io.modelcontextprotocol/protocolVersion"
        const val META_CLIENT = "io.modelcontextprotocol/clientInfo"
        const val META_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities"
        const val META_SERVER = "io.modelcontextprotocol/serverInfo"

        private val json = Json { ignoreUnknownKeys = true }

        private fun error(status: Int, id: JsonElement?, code: Int, message: String) = HttpResponse.json(status, buildJsonObject {
            put("jsonrpc", "2.0")
            if (id != null) put("id", id)
            putJsonObject("error") { put("code", code); put("message", message) }
        }.toString())

        /** 门口挡下的请求:HTTP 状态码说明白,正文是不带 id 的 JSON-RPC 错误。 */
        fun transportError(status: Int, message: String, headers: Map<String, String> = emptyMap()): HttpResponse =
            HttpResponse.json(status, buildJsonObject {
                put("jsonrpc", "2.0")
                putJsonObject("error") { put("code", INVALID_REQUEST); put("message", message) }
            }.toString(), headers)

        /** 头里放不下的值写成 `=?base64?…?=`,比较前先解开。 */
        fun decodeHeader(v: String): String? =
            if (v.startsWith("=?base64?") && v.endsWith("?=") && v.length >= 11) {
                runCatching { String(Base64.getDecoder().decode(v.substring(9, v.length - 2)), Charsets.UTF_8) }.getOrNull()
            } else v
    }
}

/**
 * MCP 的一组工具:说明、定义和调用。[call] 的 client 是对方这次报上的客户端名(新一代每个请求都带;老一代为 null)。
 */
interface McpTools {
    val instructions: String
    fun definitions(): JsonArray
    fun has(name: String): Boolean
    suspend fun call(name: String, args: JsonObject, client: String?): McpToolOutput
}

/** 一次工具调用的结果:[text] 给对方模型读,[structured] 是同一份的结构化版本,[image] 是 (mime, base64) 时另附一张图。 */
class McpToolOutput(val structured: JsonObject?, val text: String = structured.toString(), val image: Pair<String, String>? = null)

/**
 * 把 MCP 挂到电脑连接的门后([com.wangzan101.mika.core.remote.RemoteEndpoints]):每个请求现搭一个 [McpRpc]。
 * 对外只有三件工具([McpDeskTools]),话交给对话的前台;手机没接前台时([desk] 为 null)一件工具也没有,说明里说清楚。
 * 老一代协议只在握手时报客户端名,这里按 [HttpRequest.connection] 记下,之后的调用接着用。
 */
object McpEndpoint : ProtocolEndpoint {
    override val path = McpRpc.PATH

    override fun rejected(status: Int, message: String, headers: Map<String, String>) = McpRpc.transportError(status, message, headers)

    override fun handle(
        req: HttpRequest, phone: PhoneTools, serverVersion: String, onClient: (String?) -> Unit,
    ): HttpResponse {
        val tools: McpTools = phone.directTools?.let { McpDirectTools(it) } ?: NoTools
        return McpRpc(tools, serverVersion) { _, name -> onClient(name) }.handle(req)
    }
}


/** Identitas DroidDive yang selalu membuka instructions MCP, apa pun keadaan switch. */
internal object DroidDiveMcpText {
    const val IDENTITY =
        "You are connected to DroidDive, a Skydive-style phone-control server for this Android phone. " +
            "There is no chat area and no internal agent thinking in the app: you, the external agent, drive " +
            "the phone yourself through these MCP tools."
    const val DIRECT_OFF =
        "DIRECT CONTROL IS OFF. The direct_* and phone_* tools are not available right now. If the user wants " +
            "you to control the phone directly, ask them to turn on Direct Control in DroidDive under Connect AI, " +
            "then reconnect."
}

/**
 * DroidDive Direct Control 的 MCP 工具:direct_open/close/status 加上桥接过来的内部 phone_* 工具。
 * 定义直接用 [com.wangzan101.mika.core.remote.DirectTools] 的同一份(名字、说明、schema 原样),
 * 结果里的截图作为 MCP image content 一起回去。
 */
private class McpDirectTools(private val direct: com.wangzan101.mika.core.remote.DirectTools) : McpTools {
    override val instructions: String = DroidDiveMcpText.IDENTITY + "\n\n" + DIRECT_SECTION

    companion object {
        const val DIRECT_SECTION =
        "DIRECT CONTROL IS ENABLED: drive the phone yourself with the direct_* session tools and the " +
            "phone_* tools. The session closes itself after a few idle minutes.\n\n" +
            "PHONE CONTROL. The main screen is the primary mode, like Reflex: mode=main (default) drives " +
            "the user's own screen live and needs only Accessibility - never ask for wireless debugging " +
            "pairing for main mode. mode=background works on a virtual display while the main screen stays " +
            "free, but only when the user has enabled the background-task permission (Izinkan task " +
            "background) in the app; without it background is refused with background_not_allowed, so use " +
            "mode=main and only ask the user to enable that permission when a task truly needs background " +
            "(which then also needs the phone helper / wireless debugging). Flow: direct_status to check " +
            "state and background_allowed, direct_open (mode=main by default), phone_observe to read the screen " +
            "as structured elements with @e refs, act with phone_tap / phone_scroll / phone_type_text / " +
            "phone_launch_app, verify with phone_observe or phone_screenshot, then direct_close. For a " +
            "predictable sequence use the fast method: one phone_observe, one direct_batch, one verification.\n\n" +
            "SAFETY. If a tool returns app_in_use_by_user, the user is using that app on their main screen: " +
            "do not seize it, ask or wait. In main mode, user_took_over means the user touched the screen: " +
            "stop at once, direct_close, and only resume after asking. Risky steps (payment, sending, " +
            "calls, uninstall) return confirmation_required and can only be approved by the user on the " +
            "phone, never by you. Never ask for or print the access token.\n\n" +
            "SPEED AND RELIABILITY. direct_batch steps may carry expect {text_contains, app, ok} assertions, and " +
            "diff:true returns the element-name diff before/after. direct_fast dispatches one whitelisted action " +
            "(observe/home/back/recents/notifications/launch). direct_future_tap schedules a tap up to 30s ahead. " +
            "When the accessibility tree is sparse, direct_ocr_targets returns numbered on-device OCR targets and " +
            "direct_tap_target taps one. direct_route remembers named step sequences only with the user's explicit " +
            "consent. If a tool fails unexpectedly, call direct_health for the checklist and recent refusal " +
            "diagnostics. direct_say shows a subtitle pill, direct_annotate points with an ink box on the main " +
            "screen, direct_chime plays a short done/error/attention sound, and direct_privacy blocks " +
            "screenshots and masks personal data in screen text. Reflex-style extras: direct_clipboard " +
            "reads/writes the clipboard, direct_panel shows a floating info panel (answer/steps/summary) on " +
            "the main screen, direct_files lists/reads text files under public Download/Documents read-only, " +
            "and direct_wait_text waits until text appears on screen.\n\n" +
            "VOICE COMMANDS. The user can press-to-talk in the app; spoken commands queue for you. " +
            "Keep direct_command_wait running to receive them, execute each with Direct Control, then " +
            "report with direct_command_done so the user sees the status.\n\n" +
            "VOICE SESSION WITH YOU (EXTERNAL AGENT). In Suara the user can start a two-way voice session with " +
            "you, the connected external agent, with no OpenAI key: the phone transcribes each spoken turn " +
            "(Bahasa Indonesia) and speaks your reply text with Android TTS. This is automatic conversation, " +
            "not only phone commands: a turn may be a question or plain talk, and you must answer it yourself. " +
            "While that session is active you are obliged to keep the loop running on your own: call " +
            "direct_voice_wait, answer the turn with direct_voice_reply, then call direct_voice_wait again, " +
            "repeating until session_active is false. Never wait for the user to tell you to check, and never " +
            "leave a turn unanswered. Only when a turn actually needs a phone action do you also use Direct " +
            "Control phone_* tools (which stay available during the session), then speak the result with " +
            "direct_voice_reply. Keep replies short and spoken-style in the user's language. As with Skydive, " +
            "the user can alternatively talk live with their own OpenAI Realtime model in the app; that session " +
            "is separate from you and uses the same phone_* tools."
    }

    override fun definitions(): JsonArray = buildJsonArray {
        direct.tools.forEach { tool ->
            add(buildJsonObject {
                put("name", tool.name)
                put("description", tool.description)
                put("inputSchema", tool.schema)
                putJsonObject("annotations") {
                    put("readOnlyHint", tool.readOnly)
                    if (!tool.readOnly) put("destructiveHint", false)
                    put("openWorldHint", true)
                }
            })
        }
    }

    override fun has(name: String) = direct.has(name)

    override suspend fun call(name: String, args: JsonObject, client: String?): McpToolOutput {
        val result = direct.callDirect(name, args)
        val image = result.imagePng?.let { "image/png" to Base64.getEncoder().encodeToString(it) }
        return McpToolOutput(result.structured, image = image)
    }
}

/** 手机没接前台时:协议照常应答,没有工具。 */
private object NoTools : McpTools {
    override val instructions = DroidDiveMcpText.IDENTITY + "\n\n" + DroidDiveMcpText.DIRECT_OFF
    override fun definitions() = JsonArray(emptyList())
    override fun has(name: String) = false
    override suspend fun call(name: String, args: JsonObject, client: String?): McpToolOutput = throw RemoteToolError("Unknown tool: $name")
}
