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
