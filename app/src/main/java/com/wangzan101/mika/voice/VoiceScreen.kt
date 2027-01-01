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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.PageScaffold
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Voice console: press-to-talk command queue for the external agent, live
 * OpenAI Realtime session, session history and memory. No chat area.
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
    val sessionList by sessions.sessions.collectAsState()
    val notes by memory.notes.collectAsState()

    var keyText by remember { mutableStateOf("") }
    var modelText by remember { mutableStateOf(settings.model) }
    var voiceText by remember { mutableStateOf(settings.voice) }
    var hasKey by remember { mutableStateOf(settings.hasKey()) }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    val recognizer = remember { if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null }
    DisposableEffect(Unit) { onDispose { recognizer?.destroy(); live.stop() } }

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
        if (granted) live.start()
    }

    PageScaffold("Suara", onBack) {
        GroupLabel("Perintah suara ke agen")
        GroupCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (listening) "● Mendengarkan… bicara sekarang" else "Tekan, bicara, perintah masuk antrean agen terhubung.",
                    style = MikaType.Body, color = MikaTheme.colors.ink,
                )
                if (heard.isNotBlank()) Text(heard, style = MikaType.Hint, color = MikaTheme.colors.ink2)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) }, enabled = !listening) {
                    Text(if (listening) "Mendengarkan…" else "Tekan untuk bicara")
                }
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
        GroupLabel("Sesi suara live (OpenAI)")
        GroupCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    when (liveState) {
                        LiveVoiceState.Idle -> "Sesi live mati. Mikrofon hanya aktif saat sesi berjalan."
                        LiveVoiceState.Connecting -> "Menyambung ke OpenAI…"
                        LiveVoiceState.Listening -> "● Mikrofon aktif — mendengarkan"
                        LiveVoiceState.Speaking -> "● Mikrofon aktif — asisten bicara (sela untuk memotong)"
                        LiveVoiceState.Working -> "● Mikrofon aktif — mengerjakan di HP"
                        LiveVoiceState.Error -> "Error: ${liveError ?: ""}"
                    },
                    style = MikaType.Body, color = MikaTheme.colors.ink,
                )
                if (partial.isNotBlank()) Text(partial, style = MikaType.Hint, color = MikaTheme.colors.ink2)
                Spacer(Modifier.height(8.dp))
                if (liveState == LiveVoiceState.Idle || liveState == LiveVoiceState.Error) {
                    Button(onClick = { liveMicPermission.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Mulai sesi live") }
                } else {
                    OutlinedButton(onClick = { live.stop() }) { Text("Stop sesi live") }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    keyText, { keyText = it }, label = { Text(if (hasKey) "Kunci API OpenAI (sudah tersimpan, isi untuk ganti)" else "Kunci API OpenAI") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                )
                OutlinedTextField(modelText, { modelText = it }, label = { Text("Model Realtime") }, singleLine = true)
                OutlinedTextField(voiceText, { voiceText = it }, label = { Text("Suara") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (keyText.isNotBlank()) { settings.setApiKey(keyText); keyText = ""; hasKey = settings.hasKey() }
                    settings.model = modelText; settings.voice = voiceText
                }) { Text("Simpan penghubung OpenAI") }
            }
        }
        GroupLabel("Session suara")
        GroupCard {
            if (sessionList.isEmpty()) ListRow(null, "Belum ada session", "Transkrip sesi live tersimpan di sini", first = true)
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
                OutlinedTextField(noteText, { noteText = it }, label = { Text("Tambah catatan memori") })
                Spacer(Modifier.height(8.dp))
                Button(onClick = { memory.add(noteText); noteText = "" }) { Text("Simpan memori") }
            }
            notes.take(20).forEach { n -> ListRow(null, n.text, "ketuk untuk hapus", onClick = { memory.delete(n.id) }) }
        }
        Spacer(Modifier.height(24.dp))
    }
}
