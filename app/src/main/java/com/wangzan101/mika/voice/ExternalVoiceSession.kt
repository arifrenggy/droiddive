package com.wangzan101.mika.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale
import java.util.UUID

enum class ExternalVoiceState { Idle, Listening, WaitingAgent, Speaking, Error }

enum class ExternalTurnStatus { Queued, Working, Answered }

data class ExternalVoiceTurn(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val at: Long = System.currentTimeMillis(),
    var status: ExternalTurnStatus = ExternalTurnStatus.Queued,
)

/**
 * Two-way voice session with the connected external MCP agent — no OpenAI key.
 *
 * The phone listens turn by turn with [SpeechRecognizer] (id-ID), each transcript
 * queues here, the agent long-polls it with direct_voice_wait and answers with
 * direct_voice_reply, and the reply text is spoken on the phone with Android TTS.
 * A turn may be a question or plain conversation, not only a phone command: the
 * agent answers automatically every turn while the session is active, and only
 * uses Direct Control when the turn actually needs a phone action.
 *
 * This is turn-based transcript + TTS, not full-duplex audio streaming: while the
 * reply is spoken the recognizer is paused (so the phone does not hear itself),
 * and the user barges in with the on-screen interrupt button, which stops TTS and
 * resumes listening. Transcripts are saved as a local voice session record and the
 * user's memory notes ride along in direct_voice_wait as context.
 */
object ExternalVoiceSession {
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()

    private val _state = MutableStateFlow(ExternalVoiceState.Idle)
    val state: StateFlow<ExternalVoiceState> = _state.asStateFlow()
    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _turns = MutableStateFlow<List<ExternalVoiceTurn>>(emptyList())
    val turns: StateFlow<List<ExternalVoiceTurn>> = _turns.asStateFlow()
    private val _lastAgentText = MutableStateFlow("")
    val lastAgentText: StateFlow<String> = _lastAgentText.asStateFlow()

    @Volatile var isActive: Boolean = false
        private set

    private var appContext: Context? = null
    private var sessions: VoiceSessionStore? = null
    private var memory: VoiceMemoryStore? = null
    private var record: VoiceSessionRecord? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private var pendingSpeak: String? = null
    private var speakingUtteranceId: String? = null
    private var listening = false
    private var consecutiveErrors = 0

    /** Start listening. Must be called from the main thread (UI) with mic permission granted. */
    fun start(context: Context, sessionStore: VoiceSessionStore, memoryStore: VoiceMemoryStore) {
        if (isActive) return
        appContext = context.applicationContext
        sessions = sessionStore
        memory = memoryStore
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _error.value = "Pengenalan suara tidak tersedia di HP ini"
            _state.value = ExternalVoiceState.Error
            return
        }
        isActive = true
        _error.value = null
        _lastAgentText.value = ""
        synchronized(lock) { _turns.value = emptyList() }
        record = VoiceSessionRecord()
        consecutiveErrors = 0
        initTts(context.applicationContext)
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(listener)
        }
        _state.value = ExternalVoiceState.Listening
        startListening()
    }

    fun stop() {
        if (!isActive && _state.value == ExternalVoiceState.Idle) return
        isActive = false
        main.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        listening = false
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        pendingSpeak = null
        speakingUtteranceId = null
        synchronized(lock) {
            record?.let { rec ->
                rec.endedAt = System.currentTimeMillis()
                if (rec.turns.isNotEmpty()) {
                    rec.summary = rec.turns.takeLast(4).joinToString(" ") { it.text }.take(240)
                    sessions?.save(snapshot(rec))
                }
            }
            record = null
            _turns.value = emptyList()
        }
        _partial.value = ""
        _state.value = ExternalVoiceState.Idle
    }

    /** Barge-in: stop the spoken reply at once and listen again. */
    fun interrupt() {
        if (!isActive) return
        main.post {
            runCatching { tts?.stop() }
            speakingUtteranceId = null
            if (isActive) {
                _state.value = restingState()
                startListening()
            }
        }
    }

    /**
     * Long-poll for the next queued user turn (direct_voice_wait). Returns the turn
     * plus session/memory context, or turn:null on timeout. When the session is not
     * active it returns immediately so the agent knows to stop the loop.
     */
    suspend fun nextTurn(waitSeconds: Int): JsonObject {
        val deadline = System.currentTimeMillis() + waitSeconds * 1000L
        while (true) {
            if (!isActive) {
                return buildJsonObject {
                    put("ok", true)
                    put("session_active", false)
                    put("turn", JsonNull)
                    put("message", "External voice session is not active. Ask the user to start it in DroidDive > Suara > Agen eksternal, then keep calling direct_voice_wait.")
                }
            }
            val turn = synchronized(lock) {
                _turns.value.lastOrNull { it.status == ExternalTurnStatus.Queued }?.also {
                    it.status = ExternalTurnStatus.Working
                    _turns.value = _turns.value.toList()
                }
            }
            if (turn != null) {
                if (_state.value != ExternalVoiceState.Speaking) _state.value = ExternalVoiceState.WaitingAgent
                return buildJsonObject {
                    put("ok", true)
                    put("session_active", true)
                    put("session_id", record?.id ?: "")
                    put("turn", buildJsonObject {
                        put("id", turn.id); put("text", turn.text); put("at", turn.at)
                    })
                    put("history", buildJsonArray {
                        synchronized(lock) {
                            record?.turns?.takeLast(12)?.forEach { t ->
                                add(buildJsonObject {
                                    put("role", t.role); put("text", t.text); put("at", t.at)
                                })
                            }
                        }
                    })
                    put("memory", buildJsonArray {
                        memory?.notes?.value?.take(30)?.forEach { n ->
                            add(kotlinx.serialization.json.JsonPrimitive(n.text))
                        }
                    })
                    put("instruction", "Answer this turn now with direct_voice_reply (speak the answer on the phone), " +
                        "even if it is only a question or conversation. Use Direct Control phone_* tools only when a " +
                        "phone action is needed, then reply with the result. Afterwards call direct_voice_wait again " +
                        "and keep the loop running while session_active is true; do not wait for the user to tell you to check.")
                }
            }
            if (System.currentTimeMillis() >= deadline) break
            delay(250)
        }
        return buildJsonObject {
            put("ok", true)
            put("session_active", isActive)
            put("turn", JsonNull)
        }
    }

    /**
     * Speak the agent's reply on the phone (direct_voice_reply). Safe to call from
     * any thread; TTS and recognizer work is posted to the main thread.
     */
    fun reply(turnId: String?, text: String): JsonObject {
        val spoken = text.trim()
        if (spoken.isBlank()) {
            return buildJsonObject { put("ok", false); put("error", "empty_text") }
        }
        if (!isActive) {
            return buildJsonObject {
                put("ok", false); put("error", "voice_session_inactive")
                put("message", "External voice session is not active on the phone.")
            }
        }
        val capped = spoken.take(MAX_SPEAK_CHARS)
        synchronized(lock) {
            val turn = turnId?.let { id -> _turns.value.firstOrNull { it.id == id } }
                ?: _turns.value.lastOrNull { it.status == ExternalTurnStatus.Working }
            turn?.status = ExternalTurnStatus.Answered
            _turns.value = _turns.value.toList()
            record?.turns?.add(VoiceTurn("assistant", capped, System.currentTimeMillis()))
            record?.let { sessions?.save(snapshot(it)) }
        }
        _lastAgentText.value = capped
        main.post { speak(capped) }
        return buildJsonObject {
            put("ok", true)
            put("session_active", true)
            put("spoken_chars", capped.length)
            if (capped.length < spoken.length) put("truncated", true)
            put("next", "Call direct_voice_wait again now and keep answering each turn automatically while the session is active.")
        }
    }

    fun statusJson(): JsonObject = buildJsonObject {
        put("external_voice_active", isActive)
        put("external_voice_state", _state.value.name.lowercase(Locale.ROOT))
        put("external_voice_pending_turns", synchronized(lock) {
            _turns.value.count { it.status == ExternalTurnStatus.Queued }
        })
    }

    private fun snapshot(rec: VoiceSessionRecord): VoiceSessionRecord =
        VoiceSessionRecord(rec.id, rec.startedAt, rec.endedAt, rec.turns.toMutableList(), rec.summary)

    private fun restingState(): ExternalVoiceState =
        if (synchronized(lock) { _turns.value.any { it.status != ExternalTurnStatus.Answered } }) {
            ExternalVoiceState.WaitingAgent
        } else {
            ExternalVoiceState.Listening
        }

    private fun initTts(context: Context) {
        ttsReady = false
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                val idResult = engine?.setLanguage(Locale("id", "ID"))
                if (idResult == TextToSpeech.LANG_MISSING_DATA || idResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine?.language = Locale.getDefault()
                }
                engine?.setOnUtteranceProgressListener(utteranceListener)
                ttsReady = true
                pendingSpeak?.let { queued ->
                    pendingSpeak = null
                    main.post { speak(queued) }
                }
            } else {
                _error.value = "TTS Android gagal dimulai (kode $status)"
            }
        }
    }

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) = onSpeechFinished(utteranceId)
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = onSpeechFinished(utteranceId)
        override fun onStop(utteranceId: String?, interrupted: Boolean) = onSpeechFinished(utteranceId)
    }

    private fun onSpeechFinished(utteranceId: String?) {
        main.post {
            if (!isActive) return@post
            if (speakingUtteranceId != null && utteranceId != null && utteranceId != speakingUtteranceId) return@post
            speakingUtteranceId = null
            _state.value = restingState()
            startListening()
        }
    }

    private fun speak(text: String) {
        if (!isActive) return
        // Pause the recognizer while speaking so the phone does not transcribe itself.
        runCatching { recognizer?.cancel() }
        listening = false
        _partial.value = ""
        _state.value = ExternalVoiceState.Speaking
        val engine = tts
        if (engine == null || !ttsReady) {
            pendingSpeak = text
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        speakingUtteranceId = utteranceId
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            speakingUtteranceId = null
            _error.value = "TTS gagal mengucapkan balasan"
            _state.value = restingState()
            startListening()
        }
    }

    private fun startListening() {
        if (!isActive || listening || _state.value == ExternalVoiceState.Speaking) return
        val rec = recognizer ?: return
        listening = true
        runCatching {
            rec.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 800L)
            })
        }.onFailure {
            listening = false
            scheduleRestart(800)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!isActive) return
        main.postDelayed({
            if (isActive && _state.value != ExternalVoiceState.Speaking) startListening()
        }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            listening = false
            consecutiveErrors = 0
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            _partial.value = ""
            if (text.isNotBlank() && isActive) {
                synchronized(lock) {
                    _turns.value = (listOf(ExternalVoiceTurn(text = text)) + _turns.value).take(50)
                    record?.turns?.add(VoiceTurn("user", text, System.currentTimeMillis()))
                    record?.let { sessions?.save(snapshot(it)) }
                }
                if (_state.value != ExternalVoiceState.Speaking) {
                    _state.value = ExternalVoiceState.WaitingAgent
                }
            }
            // Continuous per-turn listening: keep hearing the next turn while the
            // agent thinks/acts, until a reply is spoken.
            scheduleRestart(250)
        }

        override fun onError(error: Int) {
            listening = false
            if (!isActive) return
            // Cancelling the recognizer to speak a reply surfaces as an error;
            // that is expected, not a failure.
            if (_state.value == ExternalVoiceState.Speaking) return
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    _error.value = "Izin mikrofon ditolak"
                    _state.value = ExternalVoiceState.Error
                    isActive = false
                }
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // Normal silence between turns: just listen again.
                    scheduleRestart(300)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> scheduleRestart(900)
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    consecutiveErrors++
                    _error.value = "Pengenalan suara butuh jaringan/layanan Google di HP ini; mencoba lagi…"
                    scheduleRestart(2000)
                }
                else -> {
                    consecutiveErrors++
                    if (consecutiveErrors >= 12) {
                        _error.value = "Pengenalan suara gagal berulang (kode $error). Stop lalu mulai lagi sesi."
                        _state.value = ExternalVoiceState.Error
                        isActive = false
                    } else {
                        scheduleRestart(1000)
                    }
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            _partial.value = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private const val MAX_SPEAK_CHARS = 3000
}
