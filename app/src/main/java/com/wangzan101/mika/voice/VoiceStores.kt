package com.wangzan101.mika.voice

import android.content.Context
import android.util.Base64
import com.wangzan101.mika.settings.KeystoreKeyCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Realtime voice connector settings: official OpenAI, or a custom
 * OpenAI-Realtime-compatible endpoint the user runs themselves (for example
 * huggingface/speech-to-speech `serve`, which speaks the Realtime protocol
 * over WebSocket). The API key is stored encrypted with an Android Keystore
 * key; it is entered by the user in the app and never travels over MCP/chat.
 * With a custom endpoint the key is optional (that server does no auth of its
 * own; a gateway in front of it may still require one).
 */
class OpenAiVoiceSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("openai-voice", Context.MODE_PRIVATE)
    private val cipher = KeystoreKeyCipher("droiddive-openai-voice")

    var model: String
        get() = prefs.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) { prefs.edit().putString("model", v.trim().ifEmpty { DEFAULT_MODEL }).apply() }
    var voice: String
        get() = prefs.getString("voice", DEFAULT_VOICE) ?: DEFAULT_VOICE
        set(v) { prefs.edit().putString("voice", v.trim().ifEmpty { DEFAULT_VOICE }).apply() }
    /** Custom Realtime WebSocket endpoint (ws:// or wss://); empty = official OpenAI. */
    var endpoint: String
        get() = prefs.getString("endpoint", "") ?: ""
        set(v) { prefs.edit().putString("endpoint", v.trim()).apply() }
    fun isCustomEndpoint(): Boolean = endpoint.isNotBlank()
    /** WebSocket URL to connect to, or null when a custom endpoint is not ws/wss. */
    fun resolvedUrl(): String? {
        val custom = endpoint.trim()
        if (custom.isEmpty()) return "wss://api.openai.com/v1/realtime?model=$model"
        if (!custom.startsWith("ws://") && !custom.startsWith("wss://")) return null
        if (custom.contains("model=") || model.isBlank()) return custom
        val sep = if (custom.contains("?")) "&" else "?"
        return "$custom${sep}model=$model"
    }

    fun hasKey(): Boolean = !prefs.getString("key", null).isNullOrEmpty()
    fun apiKey(): String? = prefs.getString("key", null)?.let {
        runCatching { cipher.decrypt(Base64.decode(it, Base64.NO_WRAP)).decodeToString() }.getOrNull()
    }?.takeIf { it.isNotBlank() }
    fun setApiKey(key: String) {
        if (key.isBlank()) { prefs.edit().remove("key").apply(); return }
        val enc = Base64.encodeToString(cipher.encrypt(key.trim().encodeToByteArray()), Base64.NO_WRAP)
        prefs.edit().putString("key", enc).apply()
    }
    companion object {
        const val DEFAULT_MODEL = "gpt-realtime"
        const val DEFAULT_VOICE = "marin"
    }
}

@Serializable
data class VoiceTurn(val role: String, val text: String, val at: Long)

@Serializable
data class VoiceSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val startedAt: Long = System.currentTimeMillis(),
    var endedAt: Long? = null,
    val turns: MutableList<VoiceTurn> = mutableListOf(),
    var summary: String = "",
)

/** Local voice-session history (transcripts + summary). Not a chat area. */
class VoiceSessionStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "voice/sessions.json").apply { parentFile?.mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }
    private val _sessions = MutableStateFlow(load())
    val sessions: StateFlow<List<VoiceSessionRecord>> = _sessions.asStateFlow()

    private fun load(): List<VoiceSessionRecord> =
        runCatching { json.decodeFromString<List<VoiceSessionRecord>>(file.readText()) }.getOrDefault(emptyList())
    @Synchronized fun save(record: VoiceSessionRecord) {
        val all = (listOf(record) + _sessions.value.filter { it.id != record.id }).take(100)
        _sessions.value = all
        runCatching { file.writeText(json.encodeToString(all)) }
    }
    @Synchronized fun delete(id: String) {
        _sessions.value = _sessions.value.filter { it.id != id }
        runCatching { file.writeText(json.encodeToString(_sessions.value)) }
    }
}

@Serializable
data class MemoryNote(val id: String = UUID.randomUUID().toString(), val text: String, val at: Long = System.currentTimeMillis())

/** Long-term memory notes injected into the next voice session; user can view/delete. */
class VoiceMemoryStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "voice/memory.json").apply { parentFile?.mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }
    private val _notes = MutableStateFlow(load())
    val notes: StateFlow<List<MemoryNote>> = _notes.asStateFlow()
    private fun load(): List<MemoryNote> =
        runCatching { json.decodeFromString<List<MemoryNote>>(file.readText()) }.getOrDefault(emptyList())
    @Synchronized fun add(text: String) {
        if (text.isBlank()) return
        _notes.value = (listOf(MemoryNote(text = text.trim())) + _notes.value).take(200)
        runCatching { file.writeText(json.encodeToString(_notes.value)) }
    }
    @Synchronized fun delete(id: String) {
        _notes.value = _notes.value.filter { it.id != id }
        runCatching { file.writeText(json.encodeToString(_notes.value)) }
    }
    fun contextText(): String = _notes.value.take(30).joinToString("\n") { "- ${it.text}" }
}

enum class VoiceCommandStatus { Queued, Working, Done, Failed }

data class VoiceCommand(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val at: Long = System.currentTimeMillis(),
    var status: VoiceCommandStatus = VoiceCommandStatus.Queued,
    var note: String = "",
)

/**
 * Press-to-talk command queue for the connected external agent. The agent
 * long-polls direct_command_wait, executes via Direct Control, then reports
 * status with direct_command_done. This is a command queue, not chat.
 */
object VoiceCommandQueue {
    private val _commands = MutableStateFlow<List<VoiceCommand>>(emptyList())
    val commands: StateFlow<List<VoiceCommand>> = _commands.asStateFlow()
    @Synchronized fun enqueue(text: String): VoiceCommand {
        val cmd = VoiceCommand(text = text.trim())
        _commands.value = (listOf(cmd) + _commands.value).take(50)
        return cmd
    }
    @Synchronized fun nextQueued(): VoiceCommand? =
        _commands.value.lastOrNull { it.status == VoiceCommandStatus.Queued }?.also { it.status = VoiceCommandStatus.Working; touch() }
    @Synchronized fun finish(id: String, ok: Boolean, note: String) {
        _commands.value.firstOrNull { it.id == id }?.let {
            it.status = if (ok) VoiceCommandStatus.Done else VoiceCommandStatus.Failed
            it.note = note
        }
        touch()
    }
    private fun touch() { _commands.value = _commands.value.toList() }
}
