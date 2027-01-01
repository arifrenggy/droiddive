# DroidDive

**DroidDive adalah alternatif Skydive untuk ponsel Android.**

**Alternatif Skydive untuk ponsel Android: tangan untuk agen AI Anda — beri perintah, dan pekerjaan selesai di latar belakang, atau langsung di layar Anda.**

DroidDive membuka ponsel Android untuk agen AI eksternal melalui
MCP. Agen mengoperasikan aplikasi, membaca layar, menekan, menggulir, dan mengetik
di layar virtual latar belakang sehingga Anda tetap bisa memakai ponsel seperti
biasa — atau menggerakkan layar utama secara langsung saat Anda butuh panduan.
Tidak ada model internal yang wajib dikonfigurasi dan tidak ada API key berbayar
di dalam aplikasi: **agen Anda adalah otaknya, DroidDive adalah tangannya.**

Android 12+ · Open source dan gratis · Tanpa root · Versi 0.0.1 · Package `com.droiddive.id`

| 📱 **Layar Anda tidak terganggu** Bekerja di layar virtual terpisah sementara Anda memakai ponsel | 🧩 **Bekerja dengan aplikasi apa pun** Membaca layar dan menemukan tombol seperti manusia, tanpa integrasi per aplikasi | 🖥️ **Dua mode layar** Latar belakang untuk kerja senyap, layar utama untuk panduan langsung | 🔒 **Tanpa model berbayar** Penalaran di agen Anda sendiri; aplikasi tidak butuh API key | 💬 **Chat langsung** Perintah dan balasan di percakapan yang sama, tanpa provider |

| --- | --- | --- | --- | --- |

## Apa yang Bisa Dilakukan untuk Anda

Cukup beri perintah ke agen Anda. Contohnya:

- **Aplikasi**: "Buka YouTube dan cari video tentang …", "Rangkum obrolan grup hari
 ini" — agen membuka aplikasi di latar belakang, membaca layarnya, dan melaporkan
 hasilnya tanpa mengambil alih layar Anda.
- **Panduan langsung**: "Tunjukkan cara mengubah pengaturan ini" — agen beralih ke
 mode layar utama dan menggerakkan layar Anda langkah demi langkah, dengan
 indikator yang jelas dan berhenti seketika saat Anda menyentuh layar.
- **Web**: "Bandingkan dua ponsel ini dalam tabel" — browser bawaan membaca situs
 di latar belakang dan mengembalikan perbandingannya.
- **File dan komputasi**: "Buat grafik pengeluaran dari file ini" — sandbox di
 ponsel menjalankan kode dan mengembalikan hasilnya ke chat.
- **Membuat**: gambar, video, dan audio dihasilkan oleh agen Anda dan disimpan atau
 dibagikan melalui ponsel.
- **Data ponsel dan otomasi**: kalender, alarm, pengingat, dan mini-app kecil
 dengan data dan layarnya sendiri.

## Direct Control: Kendali Penuh lewat MCP

Sakelar **Direct Control** mengekspos 36 tool MCP untuk agen eksternal:

- **Sesi:** `direct_open`, `direct_close`, `direct_status`
- **Membaca layar:** `phone_observe`, `phone_list_elements`, `phone_screenshot`,
 `phone_find`, `phone_extract`, `phone_query`, `phone_wait`
- **Aksi:** `phone_tap` (berdasarkan ref elemen), `phone_scroll`, `phone_swipe`,
 `phone_type_text`, `phone_back`, `phone_press_key`, `phone_gesture`
- **Aplikasi:** `phone_list_apps`, `phone_launch_app`, `phone_open_link`,
 `phone_share_text`, `phone_present_to_user`, `phone_take_user_app`
- **Batch:** `direct_batch` menjalankan urutan langkah yang dapat diprediksi dalam
 satu panggilan, dieksekusi di perangkat dengan safety gate yang sama, lengkap
 dengan hasil per langkah — satu kali baca, satu batch, satu verifikasi.

Tool hanya terlihat saat sakelar Direct Control menyala. Langkah berisiko
(pembayaran, SMS, panggilan, uninstall) tidak dapat disetujui melalui MCP.

| | Agen di dalam aplikasi | DroidDive Direct Control |
| --- | --- | --- |
| **Otak** | Model di dalam aplikasi | Agen AI eksternal Anda |
| **API key** | Wajib, berbayar per token | Tidak perlu di aplikasi |
| **Layar** | Latar belakang | Latar belakang **atau** layar utama |
| **Kendali** | Tugas kalimat, model memutuskan tiap langkah | Tool langsung: agen memutuskan, perangkat mengeksekusi |

## Panggil dari Mana Saja

| Dari | Caranya |
| --- | --- |
| **Direct Chat di aplikasi** | Ketik perintah di halaman chat; agen membacanya dari kotak masuk (`direct_inbox`), menunggu pesan baru secara seketika dengan `direct_wait` (long-poll, bukan polling berkala), dan membalas dengan `direct_reply` di percakapan yang sama — tanpa provider model |
| **Agen AI eksternal** | Aktifkan koneksi remote, lalu hubungkan agen Anda ke alamat MCP `https://…ts.net/mcp` dengan token akses; agen kemudian dapat membuka sesi dan mengendalikan ponsel dari mana pun |
| **Permintaan model** | Vision, pembuatan/edit media, transkripsi, text-to-speech, ringkasan memori, dan mini-app berbasis AI diarahkan ke agen eksternal melalui kotak masuk yang sama (fondasi External Agent Provider (penyedia agen eksternal)), dengan agen sebagai mesin generasinya |

## Mulai dalam Tiga Langkah

1. **Install**: unduh artifact `DroidDive-arm64-v8a` dari GitHub Actions repo ini,
  ekstrak, lalu install APK-nya (perangkat arm64).

2. **Aktifkan kontrol ponsel**: buka **Pengaturan › Kontrol HP** dan ikuti
  wizard-nya — pairing **wireless debugging** satu kali agar helper ponsel bisa
  berjalan dengan identitas shell (inilah yang memungkinkan layar virtual dan
  injeksi sentuhan tanpa root), aktifkan **Accessibility**, dan di ponsel
  Xiaomi/Redmi/POCO aktifkan juga **Debugging USB (Setelan keamanan)** di Opsi
  pengembang. Jalankan **Pemeriksaan kompatibilitas** untuk memastikan semuanya
  berfungsi. Setelah pairing, helper berjalan lokal dan tidak membutuhkan Wi-Fi.

3. **Hubungkan agen Anda**: di halaman **Hubungkan AI**, nyalakan sakelar
  **Direct Control**, aktifkan koneksi remote (Tailscale) sampai alamat
  `https://…ts.net/mcp` muncul, lalu berikan alamat itu ke agen Anda dan masukkan
  token akses melalui penyimpanan kredensial aman agen tersebut. **Jangan pernah
  menempel token di chat, repo, atau log.**

Lalu coba katakan di Direct Chat: "hallo" — balasan agen Anda muncul di percakapan
yang sama. Atau minta agen membuka aplikasi di latar belakang sementara Anda tetap
memakai layar utama.

## Dan Lainnya

- **Mode layar utama dengan pengaman sentuh**: chip indikator selalu tampil selama
 agen mengendalikan layar Anda, dan sentuhan Anda menghentikan kendali sampai sesi
 dibuka ulang secara eksplisit.
- **Browser bawaan** kelas desktop yang tetap masuk, bisa mengunduh dan mengunggah.
- **Sandbox** per percakapan yang menjalankan Python, Node, dan shell di ponsel.
- **Mini-app**: alat kecil yang dibuat di chat, masing-masing dengan data dan
 layarnya sendiri.
- **Model internal tetap opsional**: bagi yang ingin, provider model dapat
 dikonfigurasi seperti biasa — tetapi Direct Control dan Direct Chat tidak
 membutuhkannya.

## Ponsel yang Didukung

Kontrol aplikasi membutuhkan Android 12+, dengan Android 14+ direkomendasikan agar
layar virtual memiliki fokusnya sendiri. Di Android di bawah 14, layar utama dapat
kehilangan fokus input sesaat saat agen bekerja di latar belakang; semuanya tetap
berfungsi. Chat, web, dan file bekerja dari Android 10.

## Privasi & Keamanan

- Akses MCP dilindungi **bearer token per klien**; permintaan tanpa token yang
 benar ditolak.
- Direct Control **mati secara default** dan hanya mengekspos tool saat dinyalakan.
- Langkah berisiko (pembayaran, SMS, panggilan, uninstall) **tidak bisa disetujui
 melalui MCP** — persetujuan tetap di ponsel.
- Daftar aplikasi terlarang (misalnya aplikasi perbankan) dihormati sebelum layar
 dibaca atau disentuh, dan kolom kata sandi ditolak untuk pengetikan.
- Jaga token Anda seperti kata sandi: simpan hanya di penyimpanan kredensial aman,
 dan buat token baru bila token lama mungkin terekspos.

## Cara Kerja

```text
Agen AI eksternal (otak)
    │ MCP over HTTPS + bearer token
    ▼
DroidDive (tangan) ──► layar virtual background / layar utama
    │
    └──► kotak masuk Direct Chat ──► balasan agen muncul di aplikasi
```

Agen membuka sesi dengan `direct_open` (mode `background` atau `main`), membaca
layar sekali, merencanakan urutan langkah, mengeksekusinya — idealnya sebagai satu
`direct_batch` — lalu memverifikasi keadaan akhir sebelum melaporkan selesai dan
menutup sesi dengan `direct_close`. Semua langkah melewati safety gate yang sama
di perangkat.

## Build

Build rilis berjalan di GitHub Actions (`.github/workflows/droiddive-apk.yml`) dan
menghasilkan artifact `DroidDive-arm64-v8a`. Signing memakai keystore proyek dari
Actions secret; tidak ada kredensial signing di dalam repo.

## Ucapan Terima Kasih

Proyek ini tidak dibangun dari awal, melainkan dibangun di atas proyek-proyek
open source yang sudah ada. Terima kasih kepada:

- **[Mika](https://github.com/wangzan101/Mika)** oleh wangzan101 (Apache-2.0) —
 basis aplikasi ini: layar virtual background, helper ponsel, browser, sandbox,
 mini-app, dan infrastruktur MCP-nya.
- **[Reflex](https://github.com/Rafiul0008/agen-reflex)** (MIT) — inspirasi
 untuk mode layar utama, panel melayang, dan pola kendali cepat berbasis batch.

Atribusi dan teks lisensi proyek-proyek tersebut dipertahankan di `NOTICE` dan
`LICENSES/`.

## Lisensi

DroidDive berlisensi **GPL-3.0-only** — lihat `LICENSE`. Kode tambahan proyek ini
(Direct Control, Direct Chat, `direct_wait`, mode layar utama, dan dokumentasi)
dirilis di bawah GPL-3.0: siapa pun yang memodifikasi dan menyebarkannya wajib
menyertakan source code-nya.

DroidDive berbasis Mika oleh wangzan101, yang berlisensi Apache-2.0; teks lisensi
Apache-2.0 dipertahankan di `LICENSES/Apache-2.0.txt` dan atribusi upstream di
`NOTICE`. Karya turunan gabungan DroidDive didistribusikan di bawah GPL-3.0,
dengan pemberitahuan Apache-2.0 upstream tetap dipertahankan.
