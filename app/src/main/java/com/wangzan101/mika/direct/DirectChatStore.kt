package com.wangzan101.mika.direct

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * DroidDive Direct Chat / external-agent provider inbox (fork addition).
 *
 * Requests that would normally go to an internal model land here instead: chat
 * messages the user types in the app (kind=chat) and structured model requests
 * from app features (kind=vision, media, agent, transcribe, tts, summary,
 * miniapp). The external agent reads them over MCP with direct_inbox
 * and answers with direct_reply; no provider or API key is involved.
 *
 * Persisted as one JSON file so a pending message survives an app restart.
 */
class DirectChatStore private constructor(private val file: File) {

    @Serializable
    data class Entry(
        val id: String,
        val kind: String = KIND_CHAT,
        val text: String,
        val conversationId: String? = null,
        /** Structured payload for non-chat kinds (JSON text), null for plain chat. */
        val payload: String? = null,
        val createdAt: Long,
        val reply: String? = null,
        val repliedAt: Long? = null,
    ) {
        val answered: Boolean get() = reply != null
    }

    @Serializable
    private data class Stored(val entries: List<Entry> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    private fun load(): List<Entry> = runCatching {
        if (file.isFile) json.decodeFromString<Stored>(file.readText()).entries else emptyList()
    }.getOrDefault(emptyList())

    private fun save(entries: List<Entry>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(Stored.serializer(), Stored(entries.takeLast(MAX_ENTRIES))))
            tmp.renameTo(file)
        }
    }

    /** Queue a request for the external agent. Returns the stored entry. */
    fun enqueue(kind: String, text: String, conversationId: String? = null, payload: String? = null, id: String? = null): Entry {
        val entry = Entry(
            id = id ?: UUID.randomUUID().toString(),
            kind = kind.ifBlank { KIND_CHAT },
            text = text,
            conversationId = conversationId,
            payload = payload,
            createdAt = System.currentTimeMillis(),
        )
        synchronized(lock) {
            val next = (_entries.value + entry).takeLast(MAX_ENTRIES)
            _entries.value = next
            save(next)
        }
        file.parentFile?.let { DirectWebhook.notify(it, entry) }
        // Persistent MCP connections get an instant push; payload has no message text.
        com.wangzan101.mika.core.mcp.McpPush.publishDirectChat(entry.id, entry.kind, entry.conversationId, entry.createdAt)
        return entry
    }

    fun pending(kind: String? = null, includeAnswered: Boolean = false, limit: Int = 20): List<Entry> =
        _entries.value
            .filter { includeAnswered || !it.answered }
            .filter { kind == null || it.kind == kind }
            .takeLast(limit.coerceIn(1, 50))

    fun pendingCount(): Int = _entries.value.count { !it.answered }

    fun get(id: String): Entry? = _entries.value.firstOrNull { it.id == id }

    /** Answer one entry. Returns the updated entry, or null when the id is unknown. */
    fun answer(id: String, reply: String): Entry? = synchronized(lock) {
        val current = _entries.value
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return@synchronized null
        val updated = current[index].copy(reply = reply, repliedAt = System.currentTimeMillis())
        val next = current.toMutableList().also { it[index] = updated }
        _entries.value = next
        save(next)
        updated
    }

    companion object {
        const val KIND_CHAT = "chat"
        const val KIND_VISION = "vision"
        const val KIND_MEDIA = "media"
        const val KIND_AGENT = "agent"
        const val KIND_TRANSCRIBE = "transcribe"
        const val KIND_TTS = "tts"
        const val KIND_SUMMARY = "summary"
        const val KIND_MINIAPP = "miniapp"
        private const val MAX_ENTRIES = 200

        @Volatile private var instance: DirectChatStore? = null

        fun get(context: Context): DirectChatStore = instance ?: synchronized(this) {
            instance ?: DirectChatStore(
                File(context.applicationContext.filesDir, "direct-chat/inbox.json")
            ).also { instance = it }
        }
    }
}
