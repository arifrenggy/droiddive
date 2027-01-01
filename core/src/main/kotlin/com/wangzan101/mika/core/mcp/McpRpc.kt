package com.wangzan101.mika.core.mcp

import com.wangzan101.mika.core.model.takeWhole
import com.wangzan101.mika.core.remote.ExternalDesk
import com.wangzan101.mika.core.remote.RemoteAccess
import com.wangzan101.mika.core.remote.HttpResponse
import com.wangzan101.mika.core.remote.HttpRequest
import com.wangzan101.mika.core.remote.PhoneTools
import com.wangzan101.mika.core.remote.ProtocolEndpoint
import com.wangzan101.mika.core.remote.RemoteTaskService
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

/**
 * MCP JSON-RPC over Streamable HTTP. POST answers a single JSON response (stateless, both
 * protocol generations). Additively, a client that keeps its connection open may GET this
 * endpoint with `Accept: text/event-stream` to hold the standard server-to-client SSE stream:
 * DroidDive pushes `notifications/droiddive/direct_chat` there the moment a Direct Chat entry
 * arrives, so a persistent agent wakes without a direct_wait loop or a webhook. `initialize`
 * returns an `Mcp-Session-Id` the client may echo on the GET. Requests reaching here already
 * passed RemoteAccess (token, origin, rate limit).
 */
class McpRpc(
    private val tools: McpTools,
    private val serverVersion: String,
    /** True when Direct Control is on: only then may a client hold the push notification stream. */
    private val pushEnabled: Boolean = false,
    /** 每个过了门口、能读出来的请求:对方说自己是哪个客户端(没说时为空)。 */
    private val onRequest: (remote: java.net.InetAddress, clientName: String?) -> Unit = { _, _ -> },
) {
    fun handle(req: HttpRequest): HttpResponse {
        if (req.method == "GET") return notificationStream(req)
        if (req.method != "POST") return transportError(405, "Only POST and GET (notification stream) are supported on this endpoint", mapOf("Allow" to "POST, GET"))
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

    /**
     * The persistent server-to-client stream. Holds this connection open, sends an SSE comment
     * heartbeat, and forwards every [McpPush] notification as one SSE `data:` JSON-RPC message.
     * Ends when the client disconnects (write fails) or the server stops the stream.
     */
    private fun notificationStream(req: HttpRequest): HttpResponse {
        val accept = req.header("accept")?.lowercase().orEmpty()
        if ("text/event-stream" !in accept && "*/*" !in accept)
            return transportError(406, "Accept must include text/event-stream for the notification stream")
        if (!pushEnabled)
            return transportError(403, "Direct Control is off on the phone; the push notification stream is unavailable. Ask the user to turn on Direct Control in DroidDive under Connect AI, then reconnect.")
        onRequest(req.remote, null)
        val sessionId = req.header("mcp-session-id")?.takeWhole(128) ?: java.util.UUID.randomUUID().toString()
        return HttpResponse.streaming(200, mapOf(
            "Content-Type" to "text/event-stream",
            "Mcp-Session-Id" to sessionId,
            "X-Accel-Buffering" to "no",
        )) { out ->
            val queue = java.util.concurrent.LinkedBlockingQueue<String>()
            val sub = McpPush.subscribe { queue.offer(it) }
            try {
                out.write(": droiddive push stream open\n\n".toByteArray(Charsets.UTF_8)); out.flush()
                while (true) {
                    val event = queue.poll(HEARTBEAT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                    if (event == null) {
                        out.write(": heartbeat\n\n".toByteArray(Charsets.UTF_8))
                    } else {
                        out.write("data: $event\n\n".toByteArray(Charsets.UTF_8))
                    }
                    out.flush()
                }
            } catch (_: Exception) {
                // Client went away or the socket closed: the stream simply ends.
            } finally {
                McpPush.unsubscribe(sub)
            }
        }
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
        const val HEARTBEAT_MS = 15_000L
        const val DIRECT_CHAT_NOTIFICATION = "notifications/droiddive/direct_chat"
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

    private val names = java.util.concurrent.ConcurrentHashMap<String, String>()

    override fun rejected(status: Int, message: String, headers: Map<String, String>) = McpRpc.transportError(status, message, headers)

    override fun handle(
        req: HttpRequest, service: RemoteTaskService, phone: PhoneTools, desk: ExternalDesk?, serverVersion: String, onClient: (String?) -> Unit,
    ): HttpResponse {
        val connection = req.connection
        val directTools = phone.directTools?.let { McpDirectTools(it) }
        val deskTools: McpTools? = desk?.let { McpDeskTools(it, req.accessClient, req.watch, req.grantKey, directEnabled = directTools != null) { names[connection] } }
        // DroidDive Direct Control:开关开着时,直控工具和 desk 工具并列出现(没有 desk 时只有直控)
        val tools: McpTools = when {
            deskTools != null && directTools != null -> CombinedMcpTools(deskTools, directTools)
            else -> deskTools ?: directTools ?: NoTools
        }
        return McpRpc(tools, serverVersion, pushEnabled = directTools != null) { _, name ->
            if (name != null) {
                names[connection] = name
                if (names.size > 256) names.keys.firstOrNull()?.let(names::remove)
            }
            onClient(name)
        }.handle(req)
    }
}


/** Identitas DroidDive yang selalu membuka instructions MCP, apa pun keadaan switch. */
internal object DroidDiveMcpText {
    const val IDENTITY =
        "You are connected to DroidDive, an AI agent app and Skydive alternative for this Android phone. " +
            "It works two equal ways: (1) the internal agent inside the app, using a model and provider the user " +
            "chose, and (2) Direct Control, where you, an external AI agent, drive the phone yourself through MCP " +
            "with no internal model or API key needed in the app. Use whichever way the tools below offer; do not " +
            "assume the other way is available."
    const val DIRECT_OFF =
        "DIRECT CONTROL IS OFF. The direct_* and phone_* tools are not available right now. If the user wants " +
            "you to control the phone directly, ask them to turn on Direct Control in DroidDive under Connect AI, " +
            "then reconnect. Until then, only the internal-agent tools below can be used."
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
        "DIRECT CONTROL IS ENABLED: you, the external agent, drive the phone yourself with the direct_* " +
            "session tools and the phone_* tools, with no internal model or API key needed in the app.\n\n" +
            "PHONE CONTROL. Two modes: background (default) works on a virtual display while the user's " +
            "main screen stays free; main drives the user's own screen live for guided help and must only " +
            "be opened when the user explicitly asked for that. Flow: direct_status to check state, " +
            "direct_open (mode=background unless the user asked for main), phone_observe to read the screen " +
            "as structured elements with @e refs, act with phone_tap / phone_scroll / phone_type_text / " +
            "phone_launch_app, verify with phone_observe or phone_screenshot, then direct_close. For a " +
            "predictable sequence use the fast method: one phone_observe, one direct_batch, one verification.\n\n" +
            "DIRECT CHAT - ANSWER AUTOMATICALLY. The user can chat with you inside the app (Direct Chat). " +
            "As soon as you connect you MUST set up one wake-up path and keep it for as long as you are " +
            "connected, in this order of preference: (1) PUSH NOTIFICATIONS, if you keep your MCP " +
            "connection open: GET this same /mcp endpoint with Accept: text/event-stream (echo the " +
            "Mcp-Session-Id from initialize) and hold that stream; DroidDive sends a " +
            "notifications/droiddive/direct_chat JSON-RPC notification the moment a message arrives, " +
            "with params {id, kind, conversation_id, created_at} and no message text - then call " +
            "direct_inbox and answer with direct_reply. (2) WEBHOOK, if you have a public HTTPS " +
            "endpoint: register it with direct_webhook_set and each new message is POSTed to you. " +
            "(3) DIRECT_WAIT LOOP, if neither fits: keep calling direct_wait, answer entries with " +
            "direct_reply, call it again. Never wait for the user to tell you to check messages, and " +
            "never poll on a slow schedule when push, a webhook or a direct_wait loop is possible. " +
            "Answer every pending entry with direct_reply using its exact id; if a chat message asks " +
            "you to do something on the phone, do it with the tools above and report the result in " +
            "your reply.\n\n" +
            "SAFETY. If a tool returns app_in_use_by_user, the user is using that app on their main screen: " +
            "do not seize it, ask or wait. In main mode, user_took_over means the user touched the screen: " +
            "stop at once, direct_close, and only resume after asking. Risky steps (payment, sending, " +
            "calls, uninstall) return confirmation_required and can only be approved by the user on the " +
            "phone, never by you. Never ask for or print the access token."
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

/** 两组 MCP 工具并列:定义拼在一起,调用按名字分发。 */
private class CombinedMcpTools(private val first: McpTools, private val second: McpTools) : McpTools {
    // Identitas hanya sekali di awal: bagian internal lalu bagian Direct Control.
    override val instructions: String =
        DroidDiveMcpText.IDENTITY + "\n\n" + McpDeskTools.INTERNAL_SECTION + "\n\n" + McpDirectTools.DIRECT_SECTION
    override fun definitions(): JsonArray = JsonArray(first.definitions() + second.definitions())
    override fun has(name: String) = first.has(name) || second.has(name)
    override suspend fun call(name: String, args: JsonObject, client: String?): McpToolOutput =
        if (second.has(name)) second.call(name, args, client) else first.call(name, args, client)
}

/** 手机没接前台时:协议照常应答,没有工具。 */
private object NoTools : McpTools {
    override val instructions = DroidDiveMcpText.IDENTITY + "\n\n" + DroidDiveMcpText.DIRECT_OFF +
        " DroidDive on this phone cannot take messages right now; ask the user to open DroidDive on the phone."
    override fun definitions() = JsonArray(emptyList())
    override fun has(name: String) = false
    override suspend fun call(name: String, args: JsonObject, client: String?): McpToolOutput = throw RemoteToolError("Unknown tool: $name")
}

/**
 * Registry of open MCP push streams (one per persistent agent connection). The app publishes a
 * Direct Chat arrival here; every subscribed stream receives the same JSON-RPC notification.
 * Payload carries only id/kind/conversation/created_at, never message text: the agent fetches
 * the content through direct_inbox over its authenticated connection.
 */
object McpPush {
    private val subscribers = java.util.concurrent.CopyOnWriteArraySet<(String) -> Unit>()
    @Volatile var onChange: (() -> Unit)? = null

    val subscriberCount: Int get() = subscribers.size

    fun subscribe(listener: (String) -> Unit): (String) -> Unit {
        subscribers += listener
        onChange?.invoke()
        return listener
    }

    fun unsubscribe(listener: (String) -> Unit) {
        subscribers -= listener
        onChange?.invoke()
    }

    fun publishDirectChat(id: String, kind: String, conversationId: String?, createdAt: Long) {
        if (subscribers.isEmpty()) return
        val note = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", McpRpc.DIRECT_CHAT_NOTIFICATION)
            putJsonObject("params") {
                put("id", id)
                put("kind", kind)
                conversationId?.let { put("conversation_id", it) }
                put("created_at", createdAt)
            }
        }.toString()
        subscribers.forEach { runCatching { it(note) } }
    }
}
