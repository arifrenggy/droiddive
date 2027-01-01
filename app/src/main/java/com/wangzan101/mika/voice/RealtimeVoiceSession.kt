package com.wangzan101.mika.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import com.wangzan101.mika.core.remote.DirectPort
import com.wangzan101.mika.core.remote.DirectTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

enum class LiveVoiceState { Idle, Connecting, Listening, Speaking, Working, Error }

/**
 * Live two-way voice session over the OpenAI Realtime protocol (WebSocket):
 * official OpenAI, or a custom endpoint the user runs themselves such as
 * huggingface/speech-to-speech (open models, no paid key; the server is heavy
 * and runs on their own computer, never on the phone).
 * Mic PCM16 24 kHz streams only while the session is active (clear indicator in UI);
 * server VAD detects speech, barge-in cancels playback/response. The model may call
 * the same phone_* Direct Control tools an external MCP agent uses, through the same
 * dispatcher and safety gates. Transcripts are saved as a voice session record.
 */
class RealtimeVoiceSession(
    context: Context,
    private val settings: OpenAiVoiceSettings,
    private val sessions: VoiceSessionStore,
    private val memory: VoiceMemoryStore,
    private val direct: DirectPort,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(LiveVoiceState.Idle)
    val state: StateFlow<LiveVoiceState> = _state.asStateFlow()
    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var ws: WebSocket? = null
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var micJob: Job? = null
    private var current: VoiceSessionRecord? = null
    @Volatile private var active = false

    fun start() {
        if (active) return
        val url = settings.resolvedUrl()
        if (url == null) {
            _error.value = "Endpoint Realtime harus diawali ws:// atau wss://"
            _state.value = LiveVoiceState.Error
            return
        }
        val key = settings.apiKey()
        // Official OpenAI needs a key; a self-hosted Realtime server may not.
        if (!settings.isCustomEndpoint() && key.isNullOrBlank()) {
            _error.value = "Kunci API OpenAI belum diisi"; _state.value = LiveVoiceState.Error; return
        }
        active = true
        _error.value = null
        _state.value = LiveVoiceState.Connecting
        current = VoiceSessionRecord()
        val req = Request.Builder().url(url).apply {
            if (!key.isNullOrBlank()) header("Authorization", "Bearer $key")
        }.build()
        ws = http.newWebSocket(req, listener)
    }

    fun stop() {
        if (!active) return
        active = false
        micJob?.cancel(); micJob = null
        runCatching { record?.stop(); record?.release() }; record = null
        runCatching { track?.stop(); track?.release() }; track = null
        runCatching { ws?.close(1000, "stop") }; ws = null
        current?.let { rec ->
            rec.endedAt = System.currentTimeMillis()
            if (rec.turns.isNotEmpty()) {
                rec.summary = rec.turns.takeLast(4).joinToString(" ") { it.text }.take(240)
                sessions.save(rec)
            }
        }
        current = null
        _partial.value = ""
        _state.value = LiveVoiceState.Idle
    }

    private fun send(obj: JsonObject) { ws?.send(obj.toString()) }

    private fun sessionUpdate(): JsonObject {
        val tools = DirectTools(direct).tools.filter { it.name.startsWith("phone_") }.map { tool ->
            buildJsonObject {
                put("type", "function"); put("name", tool.name)
                put("description", tool.description.take(500))
                put("parameters", tool.schema)
            }
        }
        val mem = memory.contextText()
        if (settings.isCustomEndpoint()) {
            // Self-hosted Realtime servers (e.g. speech-to-speech) implement the
            // core event subset, not full OpenAI equivalence: send only the
            // fields they document, plus the same phone_* tools.
            return buildJsonObject {
                put("type", "session.update")
                put("session", buildJsonObject {
                    put("type", "realtime")
                    put("instructions",
                        "Kamu asisten suara DroidDive. Bicara Bahasa Indonesia, singkat dan jelas. " +
                        "Kamu bisa mengendalikan HP pengguna lewat tool phone_*: amati dulu (phone_observe), " +
                        "bertindak, lalu verifikasi. Langkah berisiko akan ditolak gerbang keamanan; jelaskan ke pengguna. " +
                        if (mem.isNotBlank()) "Memori pengguna:\n$mem" else "")
                    put("audio", buildJsonObject {
                        put("input", buildJsonObject {
                            put("turn_detection", buildJsonObject {
                                put("type", "server_vad")
                                put("interrupt_response", true)
                            })
                        })
                    })
                    put("tools", kotlinx.serialization.json.JsonArray(tools))
                    put("tool_choice", "auto")
                })
            }
        }
        return buildJsonObject {
            put("type", "session.update")
            put("session", buildJsonObject {
                put("type", "realtime")
                put("model", settings.model)
                put("output_modalities", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("audio")) })
                put("instructions",
                    "Kamu asisten suara DroidDive. Bicara Bahasa Indonesia, singkat dan jelas. " +
                    "Kamu bisa mengendalikan HP pengguna lewat tool phone_*: amati dulu (phone_observe), " +
                    "bertindak, lalu verifikasi. Langkah berisiko akan ditolak gerbang keamanan; jelaskan ke pengguna. " +
                    if (mem.isNotBlank()) "Memori pengguna:\n$mem" else "")
                put("audio", buildJsonObject {
                    put("input", buildJsonObject {
                        put("format", buildJsonObject { put("type", "audio/pcm"); put("rate", 24000) })
                        put("turn_detection", buildJsonObject {
                            put("type", "server_vad"); put("threshold", 0.5)
                            put("prefix_padding_ms", 300); put("silence_duration_ms", 600)
                            put("interrupt_response", true)
                        })
                        put("transcription", buildJsonObject { put("model", "gpt-4o-mini-transcribe"); put("language", "id") })
                    })
                    put("output", buildJsonObject {
                        put("format", buildJsonObject { put("type", "audio/pcm"); put("rate", 24000) })
                        put("voice", settings.voice)
                    })
                })
                put("tools", kotlinx.serialization.json.JsonArray(tools))
                put("tool_choice", "auto")
            })
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudio() {
        val rate = 24000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate),
        )
        record = rec
        val trk = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), rate))
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        track = trk
        trk.play()
        rec.startRecording()
        _state.value = LiveVoiceState.Listening
        micJob = scope.launch {
            val buf = ByteArray(2400) // 50 ms
            while (active) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    val b64 = Base64.encodeToString(buf.copyOf(n), Base64.NO_WRAP)
                    send(buildJsonObject { put("type", "input_audio_buffer.append"); put("audio", b64) })
                }
            }
        }
    }

    private fun onFunctionCall(name: String, callId: String, argsJson: String) {
        _state.value = LiveVoiceState.Working
        scope.launch {
            val args = runCatching { json.parseToJsonElement(argsJson.ifBlank { "{}" }).jsonObject }
                .getOrDefault(JsonObject(emptyMap()))
            val result = runCatching { direct.callTool(name, args).structured.toString() }
                .getOrElse { """{"ok":false,"error":"${it.message}"}""" }
            send(buildJsonObject {
                put("type", "conversation.item.create")
                put("item", buildJsonObject {
                    put("type", "function_call_output"); put("call_id", callId); put("output", result.take(12000))
                })
            })
            send(buildJsonObject { put("type", "response.create") })
            if (active) _state.value = LiveVoiceState.Listening
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            send(sessionUpdate())
            scope.launch { runCatching { startAudio() }.onFailure { _error.value = it.message; _state.value = LiveVoiceState.Error } }
        }
        override fun onMessage(webSocket: WebSocket, text: String) {
            val ev = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
            when (ev["type"]?.jsonPrimitive?.contentOrNull) {
                "input_audio_buffer.speech_started" -> {
                    // Barge-in: stop agent voice immediately.
                    runCatching { track?.pause(); track?.flush(); track?.play() }
                    send(buildJsonObject { put("type", "response.cancel") })
                    _state.value = LiveVoiceState.Listening
                }
                "response.output_audio.delta", "response.audio.delta" -> {
                    _state.value = LiveVoiceState.Speaking
                    ev["delta"]?.jsonPrimitive?.contentOrNull?.let { b64 ->
                        runCatching { val pcm = Base64.decode(b64, Base64.NO_WRAP); track?.write(pcm, 0, pcm.size) }
                    }
                }
                "response.output_audio_transcript.delta", "response.audio_transcript.delta" ->
                    _partial.value += ev["delta"]?.jsonPrimitive?.contentOrNull ?: ""
                "response.output_audio_transcript.done", "response.audio_transcript.done" -> {
                    val t = ev["transcript"]?.jsonPrimitive?.contentOrNull ?: _partial.value
                    if (t.isNotBlank()) current?.turns?.add(VoiceTurn("assistant", t, System.currentTimeMillis()))
                    _partial.value = ""
                    if (active) _state.value = LiveVoiceState.Listening
                }
                "conversation.item.input_audio_transcription.completed" -> {
                    val t = ev["transcript"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (t.isNotBlank()) current?.turns?.add(VoiceTurn("user", t, System.currentTimeMillis()))
                }
                "response.function_call_arguments.done" -> {
                    val name = ev["name"]?.jsonPrimitive?.contentOrNull ?: return
                    val callId = ev["call_id"]?.jsonPrimitive?.contentOrNull ?: return
                    onFunctionCall(name, callId, ev["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}")
                }
                "error" -> {
                    _error.value = ev["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull ?: "Realtime error"
                    _state.value = LiveVoiceState.Error
                }
            }
        }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (active) { _error.value = t.message ?: "Koneksi gagal"; _state.value = LiveVoiceState.Error }
        }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (active) stop()
        }
    }
}
