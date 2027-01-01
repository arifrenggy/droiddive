# DroidDive

**Kendalikan ponsel Android langsung dari agen AI Anda — tanpa model internal, tanpa API key berbayar di dalam aplikasi.**

DroidDive adalah aplikasi Android yang membuka ponsel Anda untuk agen AI eksternal
(misalnya Muse) melalui MCP. Agen membaca layar, menekan, menggulir, mengetik, dan
membuka aplikasi — di layar virtual latar belakang tanpa mengganggu Anda, atau
langsung di layar utama untuk panduan langsung.

- **Versi:** 0.0.1
- **Package:** `com.droiddive.id`
- **Lisensi:** GPL-3.0 (lihat bagian Lisensi)

---

## Kenapa DroidDive?

Aplikasi agen di ponsel biasanya membawa modelnya sendiri: Anda harus menyediakan
API key, membayar token, dan mempercayakan keputusan ke model di dalam aplikasi.
DroidDive membalik susunan itu. **Agen Anda adalah otaknya, DroidDive adalah
tangannya.** Semua penalaran terjadi di agen eksternal yang sudah Anda pakai;
DroidDive menyediakan akses perangkat yang aman dan terstruktur lewat MCP.

- **Tanpa model internal.** Tidak ada provider yang wajib dikonfigurasi dan tidak
  ada API key berbayar di dalam aplikasi.
- **Dua mode layar.** Bekerja di latar belakang pada layar virtual, atau gerakkan
  layar utama secara langsung saat Anda butuh panduan.
- **Chat langsung.** Beri perintah dari dalam aplikasi; agen membalas di percakapan
  yang sama.
- **Pengaman bawaan.** Sentuhan Anda menghentikan kendali layar utama, langkah
  berisiko tidak bisa disetujui dari jarak jauh, dan akses dilindungi token.

## Fitur Utama

### Direct Control (MCP)

Sakelar **Direct Control** mengekspos 36 tool MCP untuk agen eksternal, antara lain:

- **Sesi:** `direct_open`, `direct_close`, `direct_status`
- **Membaca layar:** `phone_observe`, `phone_list_elements`, `phone_screenshot`,
  `phone_find`, `phone_extract`, `phone_query`, `phone_wait`
- **Aksi:** `phone_tap` (berdasarkan ref elemen), `phone_scroll`, `phone_swipe`,
  `phone_type_text`, `phone_back`, `phone_press_key`, `phone_gesture`
- **Aplikasi:** `phone_list_apps`, `phone_launch_app`, `phone_open_link`,
  `phone_share_text`, `phone_present_to_user`, `phone_take_user_app`
- **Batch:** `direct_batch` menjalankan urutan langkah yang dapat diprediksi dalam
  satu panggilan, dieksekusi di perangkat dengan safety gate yang sama, lengkap
  dengan hasil per langkah.

Tool hanya terlihat saat sakelar Direct Control menyala. Langkah berisiko
(pembayaran, SMS, panggilan, uninstall) tidak dapat disetujui melalui MCP.

### Dua Mode Layar

- **Mode background (default):** aplikasi dibuka di layar virtual terpisah. Layar
  utama tetap bebas Anda pakai sementara agen bekerja.
- **Mode layar utama:** agen menggerakkan layar Anda secara langsung — cocok untuk
  panduan langkah demi langkah. Chip indikator selalu tampil selama mode ini aktif,
  dan **sentuhan Anda menghentikan kendali** sampai sesi dibuka ulang secara
  eksplisit.

### Direct Chat

Halaman chat aplikasi terhubung langsung ke agen eksternal, tanpa provider model.
Pesan Anda masuk ke kotak masuk persisten; agen membacanya dengan `direct_inbox`,
menunggu pesan baru secara seketika dengan `direct_wait` (long-poll, bukan polling
berkala), dan membalas dengan `direct_reply` — balasannya muncul di percakapan yang
sama. Perintah kendali ponsel juga bisa diberikan dari chat ini.

### Fondasi Muse Provider

Permintaan yang biasanya membutuhkan model — vision, pembuatan/edit media,
transkripsi, text-to-speech, ringkasan memori, dan mini-app berbasis AI — diarahkan
ke agen eksternal melalui kotak masuk yang sama, dengan agen sebagai mesin
generasinya. Fondasinya sudah tersedia; penyambungan penuh tiap fitur menyusul.

### Fitur Bawaan Lainnya

DroidDive mempertahankan kemampuan aplikasi basisnya, termasuk browser bawaan,
sandbox untuk menjalankan kode, mini-app, serta akses data ponsel dengan izin.
Model internal tetap tersedia sebagai opsi bagi yang ingin menggunakannya, tetapi
tidak wajib untuk Direct Control maupun Direct Chat.

## Cara Kerja

```text
Agen AI eksternal (otak)
        │  MCP over HTTPS + bearer token
        ▼
DroidDive (tangan) ──► layar virtual background / layar utama
        │
        └──► kotak masuk Direct Chat ──► balasan agen muncul di aplikasi
```

1. Agen membuka sesi dengan `direct_open` (mode `background` atau `main`).
2. Agen membaca layar sekali, merencanakan urutan langkah, lalu mengeksekusinya —
   idealnya sebagai satu `direct_batch`.
3. Agen memverifikasi keadaan akhir sebelum melaporkan selesai, lalu menutup sesi
   dengan `direct_close`.

## Setup, Langkah demi Langkah

### 1. Install aplikasi

Unduh artifact `DroidDive-arm64-v8a` dari GitHub Actions repo ini, ekstrak, lalu
install APK-nya (perangkat arm64, Android 12+ direkomendasikan; kontrol aplikasi
bekerja paling baik di Android 14+).

### 2. Aktifkan kontrol ponsel

Buka **Pengaturan › Kontrol HP** dan ikuti wizard-nya. DroidDive membutuhkan:

- **Wireless debugging** (pairing satu kali) agar helper ponsel bisa berjalan dengan
  identitas shell — inilah yang memungkinkan layar virtual dan injeksi sentuhan
  tanpa root.
- **Accessibility** aktif.
- Di ponsel Xiaomi/Redmi/POCO: aktifkan juga **Debugging USB (Setelan keamanan)**
  di Opsi pengembang agar ketukan dan pengetikan diterima.

Jalankan **Pemeriksaan kompatibilitas** untuk memastikan semuanya berfungsi.
Setelah pairing, helper berjalan lokal di ponsel dan tidak membutuhkan Wi-Fi.

### 3. Nyalakan Direct Control

Di halaman **Hubungkan AI**, nyalakan sakelar **Direct Control**, lalu aktifkan
koneksi remote (Tailscale) sampai statusnya siap dan alamat
`https://…ts.net/mcp` muncul.

### 4. Hubungkan agen Anda

Berikan alamat MCP tersebut ke agen AI Anda dan masukkan token akses melalui
penyimpanan kredensial aman agen tersebut. **Jangan pernah menempel token di chat,
repo, atau log.** Setelah terhubung, agen dapat mendaftar tool Direct, membuka
sesi, dan mulai bekerja; Anda juga bisa langsung mengobrol dengannya lewat
Direct Chat di aplikasi.

## Keamanan

- Akses MCP dilindungi **bearer token per klien**; permintaan tanpa token yang
  benar ditolak.
- Direct Control **mati secara default** dan hanya mengekspos tool saat dinyalakan.
- Langkah berisiko (pembayaran, SMS, panggilan, uninstall) **tidak bisa disetujui
  melalui MCP** — persetujuan tetap di ponsel.
- Mode layar utama menampilkan indikator yang jelas, dan sentuhan pengguna
  menghentikan kendali.
- Daftar aplikasi terlarang (misalnya aplikasi perbankan) dihormati sebelum layar
  dibaca atau disentuh, dan kolom kata sandi ditolak untuk pengetikan.
- Jaga token Anda seperti kata sandi: simpan hanya di penyimpanan kredensial aman,
  dan buat token baru bila token lama mungkin terekspos.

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
- **[Muse Reflex](https://github.com/Rafiul0008/muse-reflex)** (MIT) — inspirasi
  untuk mode layar utama, panel melayang, dan pola kendali cepat berbasis
  batch.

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
