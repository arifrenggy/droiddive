# DroidDive

**Alternatif Skydive untuk ponsel Android: tangan untuk agen AI Anda.**

DroidDive memberi agen AI eksternal Anda kendali langsung atas ponsel Android melalui MCP (Direct Control). Seperti Skydive, Anda juga bisa memberi perintah dengan suara dan berbicara dua arah secara live dengan model OpenAI atau agen eksternal yang Anda hubungkan sendiri. Tidak ada area chat dan tidak ada agen internal yang berpikir sendiri di dalam aplikasi: yang berpikir adalah agen eksternal Anda, atau model yang Anda pilih untuk sesi suara.

Android 12+ untuk kontrol aplikasi · Open source dan gratis · Tanpa root · Versi 0.0.1 · Package `com.droiddive.id`

## Cara kerja

1. **Direct Control (agen eksternal)** — agen AI di luar ponsel menyambung lewat MCP (remote/Tailscale, USB, atau Wi-Fi dengan token), membuka sesi, mengamati layar, bertindak, dan memverifikasi. Mode **background** bekerja di layar virtual terpisah sehingga layar utama Anda bebas; mode **layar utama** menggerakkan layar Anda langsung untuk panduan, dengan indikator jelas dan berhenti saat Anda menyentuh layar.
2. **Perintah suara** — tekan tombol bicara, ucapkan perintah (Bahasa Indonesia didukung), transkrip masuk antrean perintah. Agen terhubung mengambilnya dengan `direct_command_wait`, menjalankannya lewat Direct Control, dan melaporkan status (terkirim/dikerjakan/selesai/gagal) yang terlihat di aplikasi.
3. **Sesi suara dua arah** — di halaman **Suara** pilih lawan bicara:
   - **Agen eksternal** (tanpa kunci OpenAI) — agen AI yang sudah terhubung lewat MCP menjadi lawan bicara Anda. Ponsel mendengarkan per giliran (Bahasa Indonesia), transkrip masuk antrean sesi, agen mengambilnya dengan `direct_voice_wait` dan menjawab dengan `direct_voice_reply`; jawaban teks itu diucapkan ponsel lewat TTS Android. Ini mode otomatis untuk pertanyaan dan percakapan biasa, bukan hanya perintah kontrol HP: selama sesi aktif agen wajib menjaga loop `direct_voice_wait` → `direct_voice_reply` dan menjawab tiap giliran tanpa menunggu disuruh mengecek. Bila giliran memang butuh aksi di HP, agen memakai Direct Control seperti biasa di tengah sesi, lalu mengucapkan hasilnya. Status sesi dan indikator mikrofon terlihat jelas, dan tombol **Sela** menghentikan ucapan agen (barge-in) untuk langsung bicara lagi.
   - **OpenAI Realtime** — bicara dua arah secara live dengan model OpenAI Realtime memakai kunci API Anda sendiri (tersimpan terenkripsi di ponsel). Model dapat memanggil tool `phone_*` yang sama seperti agen eksternal, melalui gerbang keamanan yang sama. Anda bisa menyela kapan pun (barge-in).
   - **Server Realtime sendiri** — sesi Realtime yang sama bisa diarahkan ke endpoint kustom `ws://`/`wss://` milik Anda (kunci opsional), misalnya [huggingface/speech-to-speech](https://github.com/huggingface/speech-to-speech) (`speech-to-speech serve`, pipeline model terbuka VAD → STT → LLM → TTS yang berbicara protokol OpenAI Realtime), sehingga tidak perlu kunci berbayar. Jujur saja: server itu berat — patokan resminya Mac Apple Silicon 16 GB memori atau NVIDIA 24 GB VRAM, di CPU balasannya lambat — dan tidak jalan di HP; ponsel hanya menyambung ke komputer Anda (mis. `ws://192.168.1.10:8765/v1/realtime`, model `local`). Server tersebut juga tidak punya autentikasi sendiri, jadi jangan buka ke internet tanpa gateway/pengaman di depannya.

   Transkrip kedua mode tersimpan sebagai session suara lokal, dan catatan memori yang Anda kelola ikut menjadi konteks sesi berikutnya. Catatan jujur: mode agen eksternal berbasis giliran transkrip + TTS, bukan streaming audio penuh seperti OpenAI Realtime, jadi ada jeda wajar tiap giliran dan agen harus menjaga loop-nya tetap jalan; pengenalan suara Android di sebagian HP membutuhkan layanan Google/koneksi online.

## Fitur

- **Direct Control MCP (47 tool)**: sesi `direct_open`/`direct_close`/`direct_status`/`direct_batch`, 29 tool `phone_*` (amati, daftar elemen, screenshot, ketuk, gulir, ketik, buka aplikasi, tautan, dan lainnya), antrean perintah suara `direct_command_wait`/`direct_command_done`, sesi suara agen eksternal `direct_voice_wait`/`direct_voice_reply`, dan tool pendukung di bawah ini.
- **Dua mode layar**: background (layar virtual) dan layar utama dengan safeguard sentuh (`user_took_over`).
- **Koneksi**: remote/Tailscale, USB, Wi-Fi, token akses, Connect AI.
- **Phone control**: helper + wireless debugging, Accessibility, self-check kompatibilitas.
- **Subtitle, tinta & HUD**: `direct_say` (pill status di layar utama), `direct_annotate` (kotak tinta + label tepat di titik, overlay click-through dua jendela), ripple cincin di titik ketuk agen, `direct_chime` (bunyi singkat selesai/gagal/perhatian).
- **OCR target bernomor**: `direct_ocr_targets` membaca teks layar dengan OCR lokal (ML Kit) dan memberi target bernomor; `direct_tap_target` mengetuk nomor pilihan. Berguna saat pohon Accessibility miskin; tetap tunduk Privacy Mode dan kuota screenshot.
- **Batch ber-assertion & diff**: langkah `direct_batch` bisa membawa `expect` (`text_contains`, `app`, `ok`) yang diperiksa setelah langkah jalan; `diff:true` mengembalikan perbedaan nama elemen sebelum/sesudah batch.
- **Fast dispatch & future tap**: `direct_fast` menjalankan satu aksi whitelist (observe/home/back/recents/notifications/launch) tanpa overhead batch; `direct_future_tap` menjadwalkan ketuk sampai 30 detik ke depan dan batal otomatis saat sesi ditutup.
- **Route memory**: `direct_route` menyimpan urutan langkah bernama (remember/list/forget/run) hanya bila pengguna setuju menyimpannya; menjalankannya tetap lewat gerbang keamanan yang sama.
- **Diagnostik & kesehatan**: `direct_health` memberi checklist (switch, Accessibility, helper, sesi, Privacy Mode) plus penolakan terakhir beserta petunjuknya; watchdog mencoba menghidupkan lagi koneksi yang mati diam-diam, dan pemulihan setelah boot/update tetap berjalan.
- **Privacy Mode & kuota**: `direct_privacy` memblokir screenshot/baca elemen selama sesi; screenshot dibatasi 20 per 10 menit dengan audit lokal tanpa isi layar.
- **Keamanan**: daftar aplikasi terlarang, konfirmasi di ponsel untuk langkah berisiko (`confirmation_required`, agen tidak bisa menyetujui sendiri), `app_in_use_by_user`, indikator kontrol layar utama.
- **Suara**: tekan-bicara antrean perintah; sesi dua arah dengan agen eksternal terhubung MCP tanpa kunci OpenAI (transkrip per giliran + TTS Android, agen menjawab pertanyaan/percakapan secara otomatis dan tetap bisa Direct Control di tengah sesi); sesi live OpenAI Realtime dengan VAD dan barge-in; indikator mikrofon jelas (mikrofon hanya aktif saat Anda menekan/sesi berjalan).
- **Session & memori**: riwayat transkrip sesi suara dan catatan memori lokal yang bisa dilihat/dihapus.
- **Konsol hitam-putih** dengan logo robot, status koneksi, dan update check ke repo ini.

Yang sengaja **tidak** ada: area chat, Direct Chat, agen internal, sandbox/proot, browser bawaan, mini-app AI, generate media internal, tugas terjadwal internal, dan fitur telepon.

## Mulai

1. Install APK arm64, selesaikan phone control (wireless debugging) dan Accessibility.
2. Nyalakan **Direct Control**, buka **Connect AI**, salin alamat MCP + token ke agen Anda.
3. Untuk sesi suara: buka **Suara**, pilih **Agen eksternal** lalu **Mulai sesi agen eksternal** (agen Anda yang terhubung MCP akan menjawab otomatis), atau pilih **Realtime (OpenAI/sendiri)**: untuk OpenAI resmi isi kunci API, model, dan suara; untuk server sendiri isi endpoint `ws://…/v1/realtime` (kunci opsional); lalu **Mulai sesi live**.

## Terima kasih

DroidDive berdiri di atas karya open source berikut:

- [Mika](https://github.com/wangzan101/Mika) (Apache-2.0) — fondasi kontrol ponsel, layar virtual, dan MCP.
- [Muse Reflex](https://github.com/Rafiul0008/muse-reflex) (MIT) — inspirasi mode layar utama.
- [Freefall](https://github.com/colonelpanic8/freefall) (MIT) — inspirasi fitur overlay Android.
- [speech-to-speech](https://github.com/huggingface/speech-to-speech) (Apache-2.0) — pola server Realtime model terbuka yang bisa ditunjuk endpoint kustom sesi suara.

## Lisensi

DroidDive dilisensikan di bawah **GPL-3.0-only**. Bagian turunan Mika tetap tunduk pada Apache-2.0; teksnya ada di `LICENSES/Apache-2.0.txt` dan atribusinya di `NOTICE`.
