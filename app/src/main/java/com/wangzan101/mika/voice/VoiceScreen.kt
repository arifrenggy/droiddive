package com.wangzan101.mika.voice

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.wangzan101.mika.MikaApp
import com.wangzan101.mika.ui.components.ButtonKind
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.MikaButton
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.PageScaffold
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Voice console: press-to-talk command queue for the external agent, two-way
 * voice session with that external agent (direct_voice_wait/reply, no OpenAI
 * key) or live OpenAI Realtime session, session history and memory. No chat area.
 */
@Composable
fun VoiceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as MikaApp
    val settings = remember { OpenAiVoiceSettings(context) }
    val sessions = remember { VoiceSessionStore(context) }
    val memory = remember { VoiceMemoryStore(context) }
    val live = remember { RealtimeVoiceSession(context, settings, sessions, memory, app.mcp.directControl) }
    val liveState by live.state.collectAsState()
    val partial by live.partial.collectAsState()
    val liveError by live.error.collectAsState()
    val commands by VoiceCommandQueue.commands.collectAsState()
    val extState by ExternalVoiceSession.state.collectAsState()
    val extPartial by ExternalVoiceSession.partial.collectAsState()
    val extError by ExternalVoiceSession.error.collectAsState()
    val extTurns by ExternalVoiceSession.turns.collectAsState()
    val extLastAgent by ExternalVoiceSession.lastAgentText.collectAsState()
    val modePrefs = remember { context.getSharedPreferences("voice-ui", android.content.Context.MODE_PRIVATE) }
    var voiceMode by remember { mutableStateOf(modePrefs.getString("mode", "external") ?: "external") }
    val sessionList by sessions.sessions.collectAsState()
    val notes by memory.notes.collectAsState()

    var keyText by remember { mutableStateOf("") }
    var modelText by remember { mutableStateOf(settings.model) }
    var voiceText by remember { mutableStateOf(settings.voice) }
    var endpointText by remember { mutableStateOf(settings.endpoint) }
    var hasKey by remember { mutableStateOf(settings.hasKey()) }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    val recognizer = remember { if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null }
    DisposableEffect(Unit) { onDispose { recognizer?.destroy(); live.stop(); ExternalVoiceSession.stop() } }

    fun startPressToTalk() {
        val rec = recognizer ?: run { heard = "Pengenalan suara tidak tersedia di HP ini"; return }
        listening = true
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                listening = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) { heard = text; VoiceCommandQueue.enqueue(text) }
            }
            override fun onError(error: Int) { listening = false; heard = "Tidak terdengar (kode $error), coba lagi" }
            override fun onPartialResults(partialResults: Bundle?) {
                heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        rec.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        })
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startPressToTalk() else heard = "Izin mikrofon ditolak"
    }
    val liveMicPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { ExternalVoiceSession.stop(); live.start() }
    }
    val extMicPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { live.stop(); ExternalVoiceSession.start(context, sessions, memory) }
        else heard = "Izin mikrofon ditolak"
    }

    PageScaffold("Suara", onBack) {
        // 1) Perintah suara sekali tekan
        GroupLabel("Perintah suara ke agen")
        GroupCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (listening) "● Mendengarkan… bicara sekarang"
                    else "Tekan, bicara, perintah masuk antrean agen terhubung.",
                    style = MikaType.Body, color = MikaTheme.colors.ink,
                )
                if (heard.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(heard, style = MikaType.Hint, color = MikaTheme.colors.ink2)
                }
                Spacer(Modifier.height(12.dp))
                MikaButton(
                    if (listening) "Mendengarkan…" else "Tekan untuk bicara",
                    { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                    Modifier.fillMaxWidth(),
                    enabled = !listening && (extState == ExternalVoiceState.Idle || extState == ExternalVoiceState.Error),
                )
            }
            commands.take(5).forEach { cmd ->
                ListRow(null, cmd.text, when (cmd.status) {
                    VoiceCommandStatus.Queued -> "terkirim, menunggu agen"
                    VoiceCommandStatus.Working -> "dikerjakan agen"
                    VoiceCommandStatus.Done -> "selesai" + if (cmd.note.isNotBlank()) ": ${cmd.note}" else ""
                    VoiceCommandStatus.Failed -> "gagal" + if (cmd.note.isNotBlank()) ": ${cmd.note}" else ""
                })
            }
        }

        // 2) Pilihan lawan bicara: dua tombol sama lebar, teks pendek
        GroupLabel("Sesi suara dua arah")
        GroupCard {
            Column(Modifier.padding(16.dp)) {
                Text("Pilih lawan bicara", style = MikaType.Body, color = MikaTheme.colors.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (voiceMode == "external") "Agen eksternal yang terhubung MCP, tanpa kunci OpenAI."
                    else "Model Realtime OpenAI, atau server Realtime milik sendiri.",
                    style = MikaType.Hint, color = MikaTheme.colors.ink2,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    MikaButton(
                        "Agen eksternal",
                        {
                            voiceMode = "external"
                            modePrefs.edit().putString("mode", "external").apply()
                            live.stop()
                        },
                        Modifier.weight(1f),
                        kind = if (voiceMode == "external") ButtonKind.Primary else ButtonKind.Secondary,
                    )
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    MikaButton(
                        "Realtime",
                        {
                            voiceMode = "openai"
                            modePrefs.edit().putString("mode", "openai").apply()
                            ExternalVoiceSession.stop()
                        },
                        Modifier.weight(1f),
                        kind = if (voiceMode == "openai") ButtonKind.Primary else ButtonKind.Secondary,
                    )
                }
            }
        }

        // 3) Sesi aktif sesuai pilihan
        if (voiceMode == "external") {
            GroupLabel("Sesi agen eksternal")
            GroupCard {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        when (extState) {
                            ExternalVoiceState.Idle -> "Sesi mati. Mikrofon hanya aktif saat sesi berjalan."
                            ExternalVoiceState.Listening -> "● Mikrofon aktif — mendengarkan, bicara sekarang"
                            ExternalVoiceState.WaitingAgent -> "● Giliran terkirim, menunggu agen menjawab"
                            ExternalVoiceState.Speaking -> "● Agen bicara lewat speaker HP"
                            ExternalVoiceState.Error -> "Error: ${extError ?: ""}"
                        },
                        style = MikaType.Body, color = MikaTheme.colors.ink,
                    )
                    if (extPartial.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(extPartial, style = MikaType.Hint, color = MikaTheme.colors.ink2)
                    }
                    extTurns.firstOrNull()?.let { last ->
                        Spacer(Modifier.height(6.dp))
                        Text("Kamu: ${last.text}", style = MikaType.Hint, color = MikaTheme.colors.ink2)
                    }
                    if (extLastAgent.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Agen: $extLastAgent", style = MikaType.Hint, color = MikaTheme.colors.ink2)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Bicara bebas: tanya atau ngobrol, bukan hanya perintah HP. Agen menjawab " +
                            "otomatis tiap giliran; bila perlu aksi HP, agen memakai Direct Control.",
                        style = MikaType.Hint, color = MikaTheme.colors.ink2,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (extState == ExternalVoiceState.Idle || extState == ExternalVoiceState.Error) {
                        MikaButton(
                            "Mulai sesi",
                            { extMicPermission.launch(Manifest.permission.RECORD_AUDIO) },
                            Modifier.fillMaxWidth(),
                        )
                    } else {
                        if (extState == ExternalVoiceState.Speaking) {
                            MikaButton(
                                "Sela — berhenti bicara",
                                { ExternalVoiceSession.interrupt() },
                                Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        MikaButton(
                            "Stop sesi",
                            { ExternalVoiceSession.stop() },
                            Modifier.fillMaxWidth(),
                            kind = ButtonKind.Secondary,
                        )
                    }
                }
                extTurns.take(5).forEach { turn ->
                    ListRow(null, turn.text, when (turn.status) {
                        ExternalTurnStatus.Queued -> "terkirim, menunggu agen"
                        ExternalTurnStatus.Working -> "dijawab agen"
                        ExternalTurnStatus.Answered -> "sudah dijawab"
                    })
                }
            }
        }

        if (voiceMode == "openai") {
            GroupLabel("Sesi Realtime")
            GroupCard {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        when (liveState) {
                            LiveVoiceState.Idle -> "Sesi mati. Mikrofon hanya aktif saat sesi berjalan."
                            LiveVoiceState.Connecting -> if (settings.isCustomEndpoint()) "Menyambung ke server sendiri…" else "Menyambung ke OpenAI…"
                            LiveVoiceState.Listening -> "● Mikrofon aktif — mendengarkan"
                            LiveVoiceState.Speaking -> "● Asisten bicara — sela untuk memotong"
                            LiveVoiceState.Working -> "● Mengerjakan di HP"
                            LiveVoiceState.Error -> "Error: ${liveError ?: ""}"
                        },
                        style = MikaType.Body, color = MikaTheme.colors.ink,
                    )
                    if (partial.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(partial, style = MikaType.Hint, color = MikaTheme.colors.ink2)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (liveState == LiveVoiceState.Idle || liveState == LiveVoiceState.Error) {
                        MikaButton(
                            "Mulai sesi live",
                            { liveMicPermission.launch(Manifest.permission.RECORD_AUDIO) },
                            Modifier.fillMaxWidth(),
                        )
                    } else {
                        MikaButton(
                            "Stop sesi live",
                            { live.stop() },
                            Modifier.fillMaxWidth(),
                            kind = ButtonKind.Secondary,
                        )
                    }
                }
            }

            // 4) Pengaturan endpoint/kunci terpisah, label pendek, field penuh
            GroupLabel("Pengaturan Realtime")
            GroupCard {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        endpointText, { endpointText = it },
                        label = { Text("Endpoint sendiri") },
                        placeholder = { Text("Kosong = OpenAI resmi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Contoh: ws://192.168.1.10:8765/v1/realtime — server speech-to-speech " +
                            "di komputer Anda. Server itu berat (Mac 16 GB / NVIDIA 24 GB, CPU lambat) " +
                            "dan tidak jalan di HP; HP hanya menyambung ke sana.",
                        style = MikaType.Hint, color = MikaTheme.colors.ink2,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        keyText, { keyText = it },
                        label = { Text("Kunci API") },
                        placeholder = { Text(if (hasKey) "Sudah tersimpan — isi untuk ganti" else "Wajib untuk OpenAI, opsional server sendiri") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        modelText, { modelText = it },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        voiceText, { voiceText = it },
                        label = { Text("Suara") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    MikaButton(
                        "Simpan pengaturan",
                        {
                            if (keyText.isNotBlank()) { settings.setApiKey(keyText); keyText = ""; hasKey = settings.hasKey() }
                            settings.model = modelText; settings.voice = voiceText; settings.endpoint = endpointText
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // 5) Riwayat dan memori
        GroupLabel("Session suara")
        GroupCard {
            if (sessionList.isEmpty()) ListRow(null, "Belum ada session", "Transkrip sesi suara tersimpan di sini", first = true)
            sessionList.take(10).forEachIndexed { i, s ->
                ListRow(
                    null,
                    SimpleDateFormat("d MMM HH:mm", Locale("id")).format(Date(s.startedAt)) + " · ${s.turns.size} giliran",
                    s.summary.ifBlank { s.turns.lastOrNull()?.text ?: "" },
                    first = i == 0, onClick = { sessions.delete(s.id) },
                )
            }
        }
        GroupLabel("Memori")
        GroupCard {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    noteText, { noteText = it },
                    label = { Text("Catatan memori baru") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                MikaButton(
                    "Simpan memori",
                    { memory.add(noteText); noteText = "" },
                    Modifier.fillMaxWidth(),
                )
            }
            notes.take(20).forEach { n -> ListRow(null, n.text, "ketuk untuk hapus", onClick = { memory.delete(n.id) }) }
        }
        Spacer(Modifier.height(24.dp))
    }
}
