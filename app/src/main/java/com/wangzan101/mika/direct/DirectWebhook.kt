package com.wangzan101.mika.direct

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Direct Chat auto-reply push (fork addition).
 *
 * An authenticated external agent may register one HTTPS webhook with the
 * direct_webhook_set MCP tool. Every new inbox entry is POSTed there as JSON
 * so the agent wakes immediately and answers with direct_reply, instead of
 * polling. The MCP token is never sent; an optional shared secret signs the
 * body with HMAC-SHA256 (header X-DroidDive-Signature: sha256=<hex>).
 *
 * SSRF guard: HTTPS only, no redirects, and hosts resolving to loopback,
 * private, link-local or site-local addresses are rejected both when the
 * webhook is registered and again before each delivery.
 */
object DirectWebhook {

    @Serializable
    data class Config(val url: String, val secret: String? = null, val registeredAt: Long = 0)

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** True while an agent holds a direct_wait call, a push stream, or a webhook is registered. */
    private val _agentOnline = MutableStateFlow(false)
    val agentOnline: StateFlow<Boolean> = _agentOnline.asStateFlow()
    @Volatile private var waiting = 0
    @Volatile private var webhookRegistered = false

    fun waitingStarted() { synchronized(this) { waiting++; refresh() } }
    fun waitingEnded() { synchronized(this) { waiting = (waiting - 1).coerceAtLeast(0); refresh() } }
    init {
        // A persistent MCP push stream also means an agent is online and will wake instantly.
        com.wangzan101.mika.core.mcp.McpPush.onChange = { refresh() }
    }

    private fun refresh() {
        _agentOnline.value = waiting > 0 || webhookRegistered ||
            com.wangzan101.mika.core.mcp.McpPush.subscriberCount > 0
    }

    private fun configFile(dir: File) = File(dir, "webhook.json")

    fun config(dir: File): Config? = runCatching {
        val f = configFile(dir)
        if (f.isFile) json.decodeFromString<Config>(f.readText()) else null
    }.getOrNull().also { webhookRegistered = it != null; refresh() }

    /** Validate and persist a webhook. Returns an error message, or null on success. */
    suspend fun register(dir: File, url: String, secret: String?): String? {
        validate(url)?.let { return it }
        val cfg = Config(url.trim(), secret?.takeIf { it.isNotBlank() }, System.currentTimeMillis())
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val tmp = File(dir, "webhook.json.tmp")
            tmp.writeText(json.encodeToString(Config.serializer(), cfg))
            tmp.renameTo(configFile(dir))
        }
        webhookRegistered = true; refresh()
        return null
    }

    fun clear(dir: File) {
        runCatching { configFile(dir).delete() }
        webhookRegistered = false; refresh()
    }

    /** HTTPS + public-host validation. Returns an error message, or null when acceptable. */
    suspend fun validate(url: String): String? {
        val uri = runCatching { URI(url.trim()) }.getOrNull()
            ?: return "webhook url is not a valid URL."
        if (uri.scheme != "https") return "webhook url must use https."
        val host = uri.host ?: return "webhook url needs a host."
        if (host.equals("localhost", true) || host.endsWith(".local", true)) {
            return "webhook host must be a public address."
        }
        val addresses = withContext(Dispatchers.IO) {
            runCatching { InetAddress.getAllByName(host).toList() }.getOrDefault(emptyList())
        }
        if (addresses.isEmpty()) return "webhook host does not resolve."
        if (addresses.any { it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress || it.isAnyLocalAddress }) {
            return "webhook host must be a public address."
        }
        return null
    }

    /** Fire-and-forget delivery for one new inbox entry, with limited retry. */
    fun notify(dir: File, entry: DirectChatStore.Entry) {
        val cfg = config(dir) ?: return
        scope.launch {
            if (validate(cfg.url) != null) return@launch
            val body = buildJsonObject {
                put("event", "direct_chat_message")
                put("id", entry.id); put("kind", entry.kind); put("text", entry.text)
                entry.conversationId?.let { put("conversation_id", it) }
                entry.payload?.let { put("payload", it) }
                put("created_at", entry.createdAt)
            }.toString().toByteArray(Charsets.UTF_8)
            var attempt = 0
            while (attempt < 3) {
                if (post(cfg, body)) return@launch
                attempt++
                if (attempt < 3) delay(if (attempt == 1) 1_000 else 3_000)
            }
        }
    }

    private fun post(cfg: Config, body: ByteArray): Boolean = runCatching {
        val conn = URL(cfg.url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("X-DroidDive-Event", "direct_chat_message")
        cfg.secret?.let { secret ->
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val hex = mac.doFinal(body).joinToString("") { "%02x".format(it) }
            conn.setRequestProperty("X-DroidDive-Signature", "sha256=$hex")
        }
        conn.outputStream.use { it.write(body) }
        val code = conn.responseCode
        conn.disconnect()
        code in 200..299
    }.getOrDefault(false)
}
