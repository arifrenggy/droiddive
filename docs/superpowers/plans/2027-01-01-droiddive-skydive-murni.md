# DroidDive Skydive Murni — Rencana Pembongkaran

Keputusan produk (2027-01-01): DroidDive menjadi Skydive murni untuk ponsel
Android. Tidak ada agen/model internal, tidak ada chat. Agen AI eksternal
mengendalikan ponsel lewat MCP Direct Control.

## Inventaris

Dibuang: model/provider/endpoint kustom/API key/sign-in, chat agen internal,
agent loop, tugas bahasa alami, tool meja `mika_send/read/file`, Direct Chat
(inbox/wait/reply/webhook/push/presence), mini-app AI, media generate/edit
internal, memori/skill/knowledge AI, transkripsi/TTS/voice, panggilan AI,
channels (Telegram/Discord/Slack/WeChat), plugins, MCP client outbound,
sandbox/rootfs, browser internal, sesi live ChatGPT Skydive, WebRTC,
sherpa-onnx, Tesseract, ML Kit Chinese, pintu HTTP `/api/v1`.

Dipertahankan utuh: Direct Control MCP (`direct_open/close/status/batch` +
29 `phone_*` = 33 tool), mode background + layar utama + safeguard sentuh,
safeguard dispatcher (approval gate, app access, forbidden apps,
`confirmation_required`, `app_in_use_by_user`, `user_took_over`), koneksi
remote/Tailscale/USB/Wi-Fi + token, Connect AI, phone control/helper/wireless
debugging, Accessibility, OCR ML Kit Latin (dipakai `phone_observe` saat
pohon accessibility miskin), logo robot hitam-putih + UI Konsol, update
check ke repo sendiri, atribusi lisensi.

Komponen abu-abu: hanya OCR Latin yang dipakai Direct Control; sisanya hanya
melayani agen internal (port dispatcher Direct semuanya `null` selain PHONE).

## Tahap

1. Permukaan MCP murni: 33 tool, Direct Chat + tool meja + `/api/v1` ditutup,
   instruksi MCP Skydive murni. Build hijau.
2. UI konsol: root Console (status koneksi, Direct Control, phone control,
   pengaturan, about/update), rute chat/model dibuang, onboarding phone-only.
   Build hijau.
3. Paket agen internal dibuang per kelompok (chat/model/frontdesk/task/
   channel/voice/calls/miniapp/media/memory/sandbox/browser/plugin/MCP
   client) + properti `MikaApp` + manifest + dependensi/native. Build hijau
   tiap kelompok berarti.
4. README + deskripsi/topics repo Skydive murni, instruksi MCP final.
5. Audit fitur Reflex, masukkan yang layak bertahap (rencana terpisah).

## Verifikasi

- Build GitHub Actions arm64 hijau tiap tahap, artifact arm64 saja.
- Grep sisa `direct_inbox|direct_wait|direct_reply|direct_webhook|mika_send`
  di kode produksi = nol.
- Test exact-set 33 nama tool.
- Install-over data lama tidak crash (data chat/model yatim diabaikan,
  `filesDir/direct-chat` dihapus sekali).
- Test runtime Arif: kontrol background + layar utama + safeguard sentuh.

## Koreksi arah Arif (2027-01-01 15:33 WITA) — penghubung model, session, memori TETAP

Yang dibuang hanya **area chat**: UI chat agen internal, Direct Chat, tugas chat/bahasa-alami
lewat chat, tool meja. Yang **dipertahankan/dibangun kembali ramping**:

- **Penghubung model ke OpenAI** untuk sesi suara live (Realtime WebSocket; API key
  disimpan terenkripsi di perangkat, dimasukkan pengguna di Pengaturan > Suara live;
  tidak pernah lewat chat/MCP). Provider lain hanya bila relevan untuk suara live.
- **Session percakapan suara**: transkrip + ringkasan tiap sesi tersimpan lokal
  (bukan area chat; daftar sesi di Pengaturan > Suara live, bisa dihapus).
- **Memori**: catatan jangka panjang lokal terenkripsi, disuntikkan sebagai konteks
  sesi suara berikutnya; pengguna bisa lihat/hapus. Bukan memori chat agen internal.
- **Kontrol HP tetap Direct Control MCP** untuk agen eksternal. Sesi suara live
  memanggil tool `phone_*` yang sama lewat dispatcher yang sama (approval gate,
  forbidden apps, `confirmation_required` tetap berlaku; model suara tidak bisa
  menyetujui sendiri langkah berisiko).
- **Perintah suara bertingkat**: (1) tekan-bicara -> antrean perintah untuk agen
  eksternal (`direct_command_wait`/`direct_commands` + status); (2) sesi live dua
  arah OpenAI Realtime: kapsul melayang, audio/transkrip parsial streaming,
  VAD + barge-in, indikator mikrofon jelas, mikrofon hanya saat sesi aktif.
- WebRTC lama (ChatGPT Skydive) **tidak** dipertahankan: itu jalur sign-in ChatGPT
  untuk mengoperasikan layar, bukan fondasi suara live kita. Jalur live memakai
  WebSocket Realtime + AudioRecord/AudioTrack PCM (lebih sederhana, tanpa lib
  WebRTC ~12 MB/ABI). Bila nanti latensi menuntut, WebRTC OpenAI Realtime bisa
  dinilai ulang sebagai tahap tersendiri.

Urutan: build Skydive murni hijau dulu (konsol + Direct Control), lalu tahap
suara: konektor OpenAI + session/memori, tekan-bicara antrean, sesi live.

## Koreksi ruang lingkup Arif (2027-01-01 15:35 WITA) — daftar buang final yang sempit

Bukan pembongkaran besar. **Dibuang hanya:**
1. Area chat: UI chat agen internal (layar chat, composer, drawer, kartu chat),
   Direct Chat seluruhnya, tool meja `mika_send/mika_read/mika_file`.
2. Fitur telepon/panggilan yang tidak jelas: jalur telecom (dialer/in-call/
   standby panggilan telepon) — dinonaktifkan/dibuang bertahap tanpa memutus
   protokol Realtime yang dipakai sesi suara live.

**Dipertahankan:** penghubung model/provider (OpenAI untuk sesi suara live,
provider lain yang sudah ada), session percakapan, memori, Direct Control
MCP/Tailscale/USB/Wi-Fi + token, Connect AI, phone control/helper/Accessibility,
sandbox/rootfs, browser internal, mini-app, media, skill/knowledge, plugin,
channel, backup, dan fitur lain yang sudah ada kecuali yang hanya melayani
area chat/telepon. Perintah suara + sesi live dibangun di atas fondasi ini.
Tahap 3 pembongkaran besar (commit b852bf0) **dibatalkan**; basis kembali ke
tahap 2 (konsol sebagai layar utama, Direct Chat sudah dibuang) lalu area chat
UI dibuang sempit. versionCode 11.

## Prinsip final Arif (2027-01-01 15:38 WITA)

Dipertahankan hanya yang melayani **Skydive + suara live**: Direct Control
MCP/Tailscale/token/keamanan, penghubung model OpenAI untuk sesi suara live,
session, memori, perintah suara/kapsul. Dibuang semua yang hanya melayani agen
internal yang berpikir sendiri: area chat, Direct Chat, fitur telepon tidak
jelas, proot/sandbox/rootfs, browser bawaan, mini-app AI, generate media
internal, tugas terjadwal internal, tool meja, channel, plugin, dan sejenisnya.
Basis: pohon tahap 3 (b852bf0) + pulihkan ramping penghubung OpenAI, session,
memori, dan stack suara live; perbaiki error CI tahap 3. versionCode 12.
