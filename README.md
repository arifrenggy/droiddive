# DroidDive

**Alternatif Skydive untuk ponsel Android: tangan untuk agen AI Anda — beri perintah, dan pekerjaan selesai di latar belakang, atau langsung di layar Anda.**

DroidDive adalah agen AI di ponsel Android dengan **dua cara kerja yang
setara**, dan Anda bebas memilih salah satu atau memakai keduanya:

1. **Agen internal dengan model pilihan Anda** — hubungkan model dari penyedia
   yang didukung, lalu beri perintah dalam bahasa alami; model memahami
   perintah, merencanakan langkah, dan menjalankannya di ponsel.
2. **Direct Control oleh agen AI eksternal** — agen di luar ponsel
   mengendalikan perangkat secara langsung melalui MCP, tanpa model internal
   dan tanpa API key di dalam aplikasi.

Pada kedua cara itu, aplikasi dioperasikan, layar dibaca, tombol ditekan,
digulir, dan diketik di layar virtual latar belakang sehingga Anda tetap bisa
memakai ponsel seperti biasa — atau layar utama digerakkan secara langsung
saat Anda butuh panduan. Direct Control hanyalah salah satu fitur: model,
browser, sandbox, mini-app, dan fitur agen lainnya tetap tersedia penuh.

Android 12+ · Open source dan gratis · Tanpa root · Versi 0.0.1 · Package `com.droiddive.id`

| 📱 **Layar Anda tidak terganggu** Bekerja di layar virtual terpisah sementara Anda memakai ponsel | 🧩 **Bekerja dengan aplikasi apa pun** Membaca layar dan menemukan tombol seperti manusia, tanpa integrasi per aplikasi | 🖥️ **Dua mode layar** Latar belakang untuk kerja senyap, layar utama untuk panduan langsung | 🧠 **Model pilihan Anda** Hubungkan model sendiri, atau tanpa model sama sekali lewat Direct Control | 💬 **Chat langsung** Perintah dan balasan di percakapan yang sama, tanpa provider |

| --- | --- | --- | --- | --- |

## Apa yang Bisa Dilakukan untuk Anda

Cukup beri perintah, lewat chat agen internal dengan model Anda atau lewat agen
eksternal Anda. Contohnya:

- **Aplikasi**: "Buka aplikasi video dan cari topik …", "Rangkum obrolan grup hari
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

## Fitur

### Model dan penyedia (provider)

**Apa itu:** halaman **Penyedia** untuk menghubungkan model pilihan Anda sendiri
ke agen internal DroidDive, melalui API key atau sign-in pada penyedia yang
didukung, lalu memilih model yang dipakai untuk chat dan menjalankan tugas.
**Gunanya:** model menjadi otak agen internal — memahami perintah bahasa alami,
merencanakan langkah, memutuskan aksi berikutnya, membaca layar secara visual
(vision), dan mengerjakan fitur media bila penyedia mendukungnya. **Cara
pakai:** buka Pengaturan › Penyedia, hubungkan penyedia, pilih model, lalu
mulai chat; biaya pemakaian mengikuti tarif penyedia Anda. Model bersifat
pilihan: tanpa model pun Direct Control dan Direct Chat tetap berjalan penuh
dengan agen eksternal Anda sebagai otaknya.

Fitur yang bergantung pada model terhubung:

- **Chat agen internal dan tugas bahasa alami** — perintah seperti "rangkum
  obrolan grup hari ini" dipahami dan dijalankan langkah demi langkah oleh model.
- **Vision** — mendeskripsikan isi layar dan menemukan elemen secara visual
  saat struktur layar tidak cukup.
- **Gambar, video, dan audio** — membuat dan mengedit media bila penyedia
  yang terhubung mendukungnya.
- **Transkripsi dan text-to-speech** — mengubah suara menjadi teks dan
  membacakan balasan, bergantung pada penyedia.
- **Mini-app berbasis AI serta memori dan ringkasan** — alat kecil yang dibuat
  dari chat dan ringkasan percakapan yang dihasilkan model.

Ketersediaan dan kualitas fitur-fitur di atas mengikuti model dan penyedia
yang Anda hubungkan. Fitur yang tidak bergantung model — Direct Control,
Direct Chat, mode background dan layar utama, browser, sandbox, dan kontrol
aplikasi oleh agen eksternal — tetap bekerja tanpa provider apa pun.

### Direct Control lewat MCP

**Apa itu:** sakelar yang mengekspos 36 tool MCP agar agen AI eksternal mana pun
dapat mengendalikan ponsel secara langsung, tanpa model internal dan tanpa API
key di dalam aplikasi. **Gunanya:** agen Anda yang memutuskan setiap langkah,
DroidDive yang mengeksekusinya di perangkat. **Cara pakai:** nyalakan sakelar
Direct Control di halaman Hubungkan AI, hubungkan agen ke alamat MCP dengan
token akses, lalu agen membuka sesi dengan `direct_open`.

### Mode background (layar virtual)

**Apa itu:** aplikasi dibuka dan dioperasikan di layar virtual terpisah.
**Gunanya:** pekerjaan berjalan tanpa mengambil alih layar utama, sehingga ponsel
tetap bebas dipakai. **Cara pakai:** agen membuka sesi mode `background`, lalu
meluncurkan dan mengoperasikan aplikasi di dalamnya; hasil akhir dapat
ditampilkan ke layar utama bila perlu.

### Mode layar utama

**Apa itu:** agen menggerakkan layar utama secara langsung melalui Accessibility.
**Gunanya:** panduan langsung langkah demi langkah, misalnya menunjukkan cara
mengubah sebuah pengaturan. **Cara pakai:** agen membuka sesi mode `main`;
chip indikator selalu tampil selama kendali aktif, dan sentuhan pengguna
menghentikan kendali seketika sampai sesi dibuka ulang secara eksplisit.

### Baca layar dan screenshot

**Apa itu:** tool untuk membaca struktur layar (elemen beserta ref untuk
ketukan), mencari dan mengekstrak teks, menunggu elemen muncul, dan mengambil
screenshot. **Gunanya:** agen memahami isi layar seperti manusia membaca,
tanpa integrasi khusus per aplikasi. **Cara pakai:** agen membaca layar sekali,
lalu menekan elemen berdasarkan ref-nya.

### Kontrol aplikasi

**Apa itu:** tool untuk mendaftar aplikasi terpasang, meluncurkan aplikasi,
membuka tautan, membagikan teks, serta menekan, menggulir, menggeser, mengetik,
menghapus teks, dan menekan tombol sistem. **Gunanya:** hampir semua tugas
di dalam aplikasi dapat dilakukan agen. **Cara pakai:** agen meluncurkan
aplikasi target, membaca layarnya, lalu menjalankan aksi yang dibutuhkan.

### Batch perintah

**Apa itu:** `direct_batch` menjalankan urutan langkah yang dapat diprediksi
dalam satu panggilan MCP, dieksekusi di perangkat dengan safety gate yang sama
dan hasil per langkah. **Gunanya:** lebih cepat dan hemat panggilan — satu kali
baca, satu batch, satu verifikasi. **Cara pakai:** agen mengirim daftar langkah
beserta argumennya dalam satu panggilan.

### Direct Chat

**Apa itu:** halaman chat di aplikasi yang terhubung langsung ke agen eksternal
melalui kotak masuk, tanpa provider model. **Gunanya:** memberi perintah dan
menerima balasan di percakapan yang sama, termasuk perintah mengendalikan
ponsel. **Cara pakai:** ketik pesan di chat; agen membacanya dengan
`direct_inbox` dan membalas dengan `direct_reply`.

### Pemberitahuan pesan seketika

**Apa itu:** `direct_wait`, long-poll yang menahan koneksi sampai ada pesan
Direct Chat baru, lalu kembali seketika. **Gunanya:** agen langsung tahu saat
pesan masuk, tanpa polling berkala dan tanpa menunggu lama. **Cara pakai:**
agen menunggu dengan `direct_wait`, membalas, lalu menunggu lagi.

### Penyedia agen eksternal

**Apa itu:** fondasi untuk mengarahkan permintaan yang biasanya butuh model —
vision, pembuatan/edit gambar, video, dan audio, transkripsi, text-to-speech,
ringkasan memori, dan mini-app berbasis AI — ke agen eksternal melalui kotak
masuk yang sama. **Status:** fondasi kotak masuk dan jenis permintaannya sudah
ada; pengalihan otomatis seluruh fitur model masih dalam pengembangan.
**Cara pakai:** permintaan masuk sebagai entri berjenis tertentu dan dijawab
agen melalui `direct_reply`.

### Browser bawaan

**Apa itu:** browser kelas desktop di dalam aplikasi yang dapat membaca situs,
tetap masuk ke akun, mengunduh, dan mengunggah. **Gunanya:** riset web dan
tugas situs web di latar belakang. **Cara pakai:** beri perintah riset atau
tugas web kepada agen.

### Sandbox dan file

**Apa itu:** lingkungan per percakapan yang menjalankan Python, Node, dan shell
di ponsel, beserta akses file perangkat. **Gunanya:** mengolah data, membuat
grafik dan dokumen, dan menjalankan kode tanpa komputer lain. **Cara pakai:**
minta agen mengerjakan file atau perhitungan tertentu.

### Mini-app

**Apa itu:** alat kecil yang dibuat di chat, masing-masing dengan data dan
layarnya sendiri. **Gunanya:** pencatat, kalkulator khusus, dan alat bantu
pribadi tanpa memasang aplikasi baru. **Cara pakai:** minta agen membuatkan
alat yang dibutuhkan.

### Koneksi remote

**Apa itu:** alamat MCP HTTPS dengan token akses per klien, sehingga agen dapat
terhubung dari mana pun; tersedia juga koneksi lokal melalui USB dan jaringan
lokal/VPN pribadi. **Gunanya:** kendali ponsel tidak terikat satu jaringan.
**Cara pakai:** aktifkan koneksi di halaman Hubungkan AI dan berikan alamatnya
ke agen; token dimasukkan melalui penyimpanan kredensial aman, jangan pernah
ditempel di chat atau log.

### Keamanan dan konfirmasi di ponsel

**Apa itu:** Direct Control mati secara default; akses MCP dilindungi token;
daftar aplikasi terlarang dihormati; kolom kata sandi ditolak untuk
pengetikan. **Gunanya:** kendali hanya berjalan atas izin pengguna.
**Cara pakai:** langkah berisiko seperti pembayaran, SMS, panggilan, dan
uninstall tidak dapat disetujui melalui MCP — persetujuan selalu di ponsel.

### Agen internal

**Apa itu:** mode agen bawaan aplikasi yang bekerja dengan model terhubung
(lihat **Model dan penyedia** di atas), mencakup chat, kontrol ponsel, web,
file, data ponsel, dan otomasi terjadwal. **Gunanya:** pengalaman lengkap
dalam satu aplikasi — beri perintah dalam bahasa alami dan agen internal
menyelesaikannya, tanpa agen eksternal. **Cara pakai:** hubungkan penyedia dan
pilih model di Pengaturan › Penyedia, aktifkan kontrol ponsel, lalu mulai chat.
Mode ini setara dengan Direct Control; keduanya dapat dipakai bergantian
sesuai kebutuhan.

## Direct Control: Kendali Penuh lewat MCP

Direct Control adalah salah satu dari dua cara kerja DroidDive; cara lainnya
adalah agen internal dengan model terhubung. Sakelar **Direct Control**
mengekspos 36 tool MCP untuk agen eksternal:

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

| | Agen internal (model terhubung) | Direct Control (agen eksternal) |
| --- | --- | --- |
| **Otak** | Model pilihan Anda yang terhubung ke aplikasi | Agen AI eksternal Anda |
| **API key** | Sesuai penyedia model Anda | Tidak perlu di aplikasi |
| **Layar** | Latar belakang | Latar belakang **atau** layar utama |
| **Kendali** | Tugas kalimat, model memutuskan tiap langkah | Tool langsung: agen memutuskan, perangkat mengeksekusi |

## Panggil dari Mana Saja

| Dari | Caranya |
| --- | --- |
| **Chat agen internal** | Hubungkan model di Pengaturan › Penyedia, lalu beri perintah bahasa alami di halaman chat; model merencanakan dan menjalankan tugasnya di ponsel |
| **Direct Chat di aplikasi** | Ketik perintah di halaman chat; agen membacanya dari kotak masuk (`direct_inbox`), menunggu pesan baru secara seketika dengan `direct_wait` (long-poll, bukan polling berkala), dan membalas dengan `direct_reply` di percakapan yang sama — tanpa provider model |
| **Agen AI eksternal** | Aktifkan koneksi remote, lalu hubungkan agen Anda ke alamat MCP HTTPS yang ditampilkan aplikasi dengan token akses; agen kemudian dapat membuka sesi dan mengendalikan ponsel dari mana pun |
| **Permintaan model** | Vision, pembuatan/edit media, transkripsi, text-to-speech, ringkasan memori, dan mini-app berbasis AI diarahkan ke agen eksternal melalui kotak masuk yang sama (fondasi External Agent Provider (penyedia agen eksternal)), dengan agen sebagai mesin generasinya |

## Mulai dalam Tiga Langkah

1. **Install**: unduh artifact `DroidDive-arm64-v8a` dari GitHub Actions repo ini,
  ekstrak, lalu install APK-nya (perangkat arm64).

2. **Aktifkan kontrol ponsel**: buka **Pengaturan › Kontrol HP** dan ikuti
  wizard-nya — pairing **wireless debugging** satu kali agar helper ponsel bisa
  berjalan dengan identitas shell (inilah yang memungkinkan layar virtual dan
  injeksi sentuhan tanpa root), aktifkan **Accessibility**, dan di ponsel
  beberapa merek ponsel juga perlu mengaktifkan **Debugging USB (Setelan keamanan)** di Opsi
  pengembang. Jalankan **Pemeriksaan kompatibilitas** untuk memastikan semuanya
  berfungsi. Setelah pairing, helper berjalan lokal dan tidak membutuhkan Wi-Fi.

3. **Pilih cara kerja Anda** — hubungkan model untuk agen internal di
  **Pengaturan › Penyedia** (API key atau sign-in penyedia yang didukung, lalu
  pilih model), dan/atau hubungkan agen eksternal Anda: di halaman **Hubungkan AI**, nyalakan sakelar
  **Direct Control**, aktifkan koneksi remote sampai alamat MCP HTTPS muncul, lalu berikan alamat itu ke agen Anda dan masukkan
  token akses melalui penyimpanan kredensial aman agen tersebut. **Jangan pernah
  menempel token di chat, repo, atau log.**

Lalu coba kirim pesan apa pun di Direct Chat — balasan agen Anda muncul di percakapan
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
- **Model pilihan Anda**: hubungkan penyedia dan model untuk agen internal
 dengan chat bahasa alami, vision, dan fitur media; Direct Control dan Direct
 Chat tetap berjalan tanpa model bila Anda lebih suka agen eksternal.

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
Model terhubung (otak agen internal) ──► chat bahasa alami di aplikasi
Agen AI eksternal (otak Direct Control)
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
