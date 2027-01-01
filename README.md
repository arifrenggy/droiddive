# DroidDive

**Alternatif Skydive untuk ponsel Android: tangan untuk agen AI Anda — beri perintah, dan pekerjaan selesai di latar belakang, atau langsung di layar Anda.**

DroidDive adalah agen AI di ponsel Android dengan **dua cara kerja yang setara**, dan Anda bebas memilih salah satu atau memakai keduanya:

1. **Agen internal dengan model pilihan Anda** — hubungkan model dari penyedia yang didukung, lalu beri perintah dalam bahasa alami; model memahami perintah, merencanakan langkah, dan menjalankannya di ponsel.
2. **Direct Control oleh agen AI eksternal** — agen di luar ponsel mengendalikan perangkat secara langsung melalui MCP, tanpa model internal dan tanpa API key di dalam aplikasi.

Pada kedua cara itu, aplikasi dioperasikan, web dijelajahi, kode dijalankan, gambar dan video dibuat, panggilan dijawab dan dilakukan, serta data ponsel dibaca dan ditulis. Pekerjaan berjalan di layar virtual latar belakang sehingga Anda tetap bisa memakai ponsel seperti biasa — atau layar utama digerakkan secara langsung saat Anda butuh panduan. Direct Control hanyalah salah satu fitur: model, browser, sandbox, mini-app, panggilan, memori, dan fitur agen lainnya tetap tersedia penuh.

Android 10+ untuk chat, web, dan file · Android 12+ untuk kontrol aplikasi · Open source dan gratis · Tanpa root · Versi 0.0.1 · Package `com.droiddive.id`

| 📱 **Layar Anda tidak terganggu** Bekerja di layar virtual terpisah sementara Anda memakai ponsel | 🧩 **Bekerja dengan aplikasi apa pun** Membaca layar dan menemukan tombol seperti manusia, tanpa integrasi per aplikasi | 🖥️ **Dua mode layar** Latar belakang untuk kerja senyap, layar utama untuk panduan langsung | 🧠 **Model pilihan Anda** Hubungkan model sendiri, atau tanpa model sama sekali lewat Direct Control | 🔒 **Data tetap di ponsel Anda** Tanpa server perantara; aplikasi hanya berbicara ke penyedia yang Anda pilih |

| --- | --- | --- | --- | --- |

## Apa yang Bisa Dilakukan untuk Anda

Cukup beri perintah, lewat chat agen internal dengan model Anda atau lewat agen eksternal Anda. Contohnya:

- **Aplikasi**: "Pesan makanan yang sama seperti terakhir kali", "Simpan tiga tempat teratas ini", "Rangkum obrolan grup hari ini" — agen membuka aplikasi di latar belakang, membaca layarnya, dan melaporkan hasilnya tanpa mengambil alih layar Anda. Login, kode verifikasi, dan pembayaran diserahkan kepada Anda.
- **Panduan langsung**: "Tunjukkan cara mengubah pengaturan ini" — agen beralih ke mode layar utama dan menggerakkan layar Anda langkah demi langkah, dengan indikator yang jelas dan berhenti seketika saat Anda menyentuh layar.
- **Web**: "Bandingkan dua ponsel ini dalam tabel", "Unduh PDF makalah ini dan terjemahkan" — browser bawaan kelas desktop membaca situs di latar belakang, tetap masuk ke akun Anda, bisa mengunduh dan mengunggah, dan mengembalikan hasilnya beserta sumber.
- **File dan komputasi**: "Ke mana uang saya bulan lalu? Buat grafiknya", "Jadikan foto struk bulan ini satu PDF", "Transkripsikan rekaman ini jadi catatan rapat", "Gabungkan tabel di tangkapan layar ini jadi satu Excel" — sandbox Linux per percakapan menjalankan Python, Node, dan shell di ponsel.
- **Membuat**: "Buat poster untuk acara akhir pekan ini", kirim foto lalu "ganti latarnya jadi pantai", "buat video 5 detik dari foto ini" — gambar, video, dan audio dihasilkan dengan kunci penyedia Anda sendiri, atau oleh agen eksternal Anda lalu disimpan dan dibagikan melalui ponsel.
- **Panggilan**: "Telepon tukang servis dan tanyakan jam berapa ia bisa datang besok" — panggilan dijawab dan dilakukan untuk Anda, lalu ringkasan dan tindak lanjutnya dituliskan.
- **Data ponsel**: "Pindahkan rapat besok ke jam 4 dan beri tahu semua yang diundang", "Aplikasi apa yang paling sering saya pakai 7 hari terakhir?", "Nyalakan Jangan Ganggu dan matikan jam 7 besok".
- **Otomasi**: "Lakukan check-in harian saya di aplikasi belanja ini, dan setiap hari jam 8 mulai sekarang", "Beri tahu saya kalau harganya turun lebih dari sekian", "Setiap pagi jam 8, periksa isu baru dan urutkan bug-nya".
- **Mini-app**: "Buatkan pelacak asupan air", "Berapa banyak air yang saya minum minggu ini?" — alat kecil yang dibuat di chat, masing-masing dengan data dan layarnya sendiri.

## Fitur

### Model dan penyedia (provider)

**Apa:** Agen internal berjalan dengan model yang Anda hubungkan sendiri. **Guna:** Anda memilih otak, harga, dan penyedia; aplikasi tidak mengunci Anda ke satu layanan. **Cara pakai:** Pengaturan › Model, masukkan API key, atau masuk dengan akun penyedia yang didukung.

- Preset penyedia antara lain DeepSeek, Kimi, MiniMax, OpenRouter, Anthropic, Gemini, OpenAI, xAI, Mistral, Groq, Cloudflare Workers AI, Ollama, LM Studio, dan lainnya; penyedia lain bisa lewat pilihan Custom dengan endpoint kompatibel OpenAI, Anthropic, Gemini, atau OpenAI Responses — termasuk model yang berjalan di komputer Anda sendiri di jaringan lokal.
- Tanpa API key, Anda bisa masuk dengan akun ChatGPT, xAI/Grok, atau OpenRouter yang didukung.
- Biaya pemakaian mengikuti tarif penyedia Anda; aplikasinya sendiri gratis.
- Fitur yang bergantung pada model: chat agen internal dan tugas bahasa alami, vision (memahami layar dan gambar), pembuatan/edit gambar-video-audio, transkripsi dan text-to-speech, mini-app berbasis AI, serta memori dan ringkasannya. Ketersediaannya mengikuti kemampuan penyedia yang terhubung.
- Model bersifat opsional: tanpa model pun Direct Control dan Direct Chat tetap jalan penuh.

### Agen internal dan chat

**Apa:** Percakapan dengan agen di dalam aplikasi yang memahami perintah bahasa alami dan menjalankannya langkah demi langkah. **Guna:** Satu kalimat menjadi pekerjaan selesai, tanpa Anda membuka aplikasi satu per satu. **Cara pakai:** Ketik atau tahan untuk bicara di halaman chat.

- Bekerja sambil Anda mengoreksi: tambah, perbaiki, atau hentikan kapan pun saat tugas berjalan; setelah berhenti, katakan "lanjutkan" dan pekerjaan diteruskan dari tempat terakhir.
- Tugas tersimpan dan multi-langkah: simpan perintah yang sering dipakai sebagai templat dengan bagian kosong, rangkai beberapa langkah dan semuanya dijalankan berurutan.
- Mode otonom secara default langsung mengerjakan; matikan di Pengaturan › Kontrol HP agar agen bertanya dulu sebelum membayar, menelepon, atau meng-uninstall dan mereset aplikasi.
- Setiap langkah bisa dilihat ulang: apa yang ditekan dan diketik di tiap tahap, plus pemakaian token per hari dan per penyedia.

### Kapsul melayang dan tanya layar ini

**Apa:** Kapsul kecil melayang di atas aplikasi lain. **Guna:** Memanggil agen tanpa meninggalkan aplikasi yang sedang Anda pakai, termasuk menanyakan layar yang sedang Anda lihat. **Cara pakai:** Ketuk kapsul, pilih **Tanya layar ini**, lalu ketik atau bicara: "bagaimana sebaiknya saya membalas?", "simpan tempat-tempat ini".

- Iklan splash dilewati otomatis dalam sekejap.
- Jadikan aplikasi asisten digital default dan tekan lama tombol daya untuk memanggilnya dengan layar saat ini terlampir, di aplikasi apa pun, tanpa root.

### Mode background (layar virtual)

**Apa:** Aplikasi dibuka dan dioperasikan di layar virtual terpisah yang tidak terlihat. **Guna:** Agen bekerja sementara Anda tetap memakai ponsel seperti biasa — menonton video, membalas chat, apa pun. **Cara pakai:** Mode default untuk agen internal maupun Direct Control (`direct_open` mode `background`).

- Membaca struktur UI dan menemukan tombol seperti manusia, tanpa integrasi per aplikasi; tangkapan layar dipakai bila struktur tidak cukup.
- Aplikasi yang sedang Anda pakai di layar utama tidak direbut; agen menolak membukanya di latar belakang dan memberi tahu alasannya.
- Hasil pekerjaan bisa ditampilkan ke layar utama saat selesai, atau aplikasi yang sedang Anda buka bisa diambil alih ke latar belakang untuk dilanjutkan di sana.

### Mode layar utama

**Apa:** Agen menggerakkan layar utama Anda secara langsung melalui Accessibility. **Guna:** Panduan langsung langkah demi langkah, demonstrasi, dan situasi di mana Anda memang ingin melihat serta mengikuti setiap gerakan. **Cara pakai:** Direct Control dengan `direct_open` mode `main`.

- Chip indikator selalu tampil selama layar utama dikendalikan, jadi tidak pernah ada kendali diam-diam.
- **Pengaman sentuh:** sentuhan Anda menghentikan kendali seketika; sesi harus dibuka ulang secara eksplisit sebelum agen bergerak lagi.
- Aplikasi terlarang diperiksa sebelum layar dibaca atau disentuh, dan kolom kata sandi ditolak untuk pengetikan.

### Baca layar, screenshot, dan vision

**Apa:** Agen membaca elemen layar beserta referensinya, mengambil tangkapan layar, mencari dan mengekstrak teks, serta menunggu keadaan tertentu. **Guna:** Keputusan berdasarkan isi layar sebenarnya, bukan tebakan koordinat. **Cara pakai:** Otomatis di agen internal; di Direct Control lewat `phone_observe`, `phone_list_elements`, `phone_screenshot`, `phone_find`, `phone_extract`, `phone_query`, `phone_wait`, `phone_event`, `phone_dialog`, dan `phone_diagnose`.

- Halaman pembayaran dan entri kata sandi memblokir tangkapan layar; di sana agen meminta Anda mengambil alih.
- Dengan model vision, agen juga memahami gambar dan isi visual layar.

### Kontrol aplikasi

**Apa:** Membuka, menekan, menggulir, menggeser, mengetik, menghapus teks, kembali, menekan tombol, dan gestur di aplikasi apa pun. **Guna:** Pekerjaan nyata di aplikasi yang sudah Anda pakai, tanpa API khusus per aplikasi. **Cara pakai:** Beri perintah ke agen internal, atau tool `phone_launch_app`, `phone_tap` (berdasarkan ref elemen), `phone_scroll`, `phone_swipe`, `phone_type_text`, `phone_clear_text`, `phone_back`, `phone_press_key`, `phone_gesture`, `phone_set_wheel`, `phone_run`, dan `phone_system_command` di Direct Control.

- Daftar aplikasi terpasang, buka tautan, dan bagikan teks tersedia sebagai tool tersendiri (`phone_list_apps`, `phone_open_link`, `phone_share_text`).
- Pengetahuan penggunaan bawaan untuk banyak aplikasi dan situs populer membuat agen lebih cepat menemukan jalan; yang tidak terdaftar tetap bekerja karena layar dibaca langsung.

### Browser bawaan

**Apa:** Browser kelas desktop di dalam aplikasi yang tetap masuk ke akun Anda. **Guna:** Riset web, perbandingan, unduhan, dan unggahan di latar belakang tanpa mengganggu browser utama Anda. **Cara pakai:** Minta agen membuka, membaca, atau membandingkan halaman; hasil dikembalikan ke chat beserta sumbernya.

### Sandbox, file, dan kode

**Apa:** Setiap percakapan punya sandbox Linux yang menjalankan Python, Node, dan shell di ponsel, dengan akses file percakapan dan file perangkat yang Anda izinkan. **Guna:** Analisis data, grafik, konversi dokumen, PDF, spreadsheet, dan pekerjaan komputasi lain langsung di ponsel. **Cara pakai:** Lampirkan file dan beri perintah, misalnya "buat grafik pengeluaran dari file ini". Catatan: agar APK tetap kecil, runtime sandbox (sekitar 61 MB) tidak ikut di dalam APK; runtime diunduh sekali dari rilis resmi proyek saat sandbox pertama dipakai (atau lewat Pengaturan), diverifikasi checksum-nya, lalu tersimpan di ponsel. Tanpa unduhan pertama itu, fitur sandbox belum bisa berjalan dan butuh koneksi internet.

### Mini-app

**Apa:** Alat kecil yang dibuat agen di dalam chat, masing-masing dengan data dan layarnya sendiri. **Guna:** Pelacak, daftar, kalkulator, dan formulir pribadi tanpa memasang aplikasi baru. **Cara pakai:** "Buatkan pelacak asupan air"; tugas terjadwal dan pengingat bisa menulis ke mini-app tersebut.

### Telepon, SMS, dan data ponsel

**Apa:** Membaca dan menulis data ponsel yang Anda izinkan: SMS, kalender, kontak, statistik penggunaan, dan pengaturan sistem tertentu. **Guna:** "Pindahkan rapat besok dan beri tahu yang diundang" selesai dalam satu perintah. **Cara pakai:** Beri izin yang diminta, lalu beri perintah; pengiriman SMS dan tindakan sensitif lain tetap melalui gerbang konfirmasi.

### Alarm, kalender, dan tugas terjadwal

**Apa:** Alarm, timer, acara kalender, pengingat, dan tugas berulang yang berjalan pada waktunya. **Guna:** Otomasi harian seperti check-in, pemantauan harga, dan laporan pagi. **Cara pakai:** "Setiap hari jam 8, periksa isu baru dan urutkan bug-nya" — agen menyepakati aturannya dan mengonfirmasi jadwalnya.

### Panggilan dan voice

**Apa:** Menjawab dan melakukan panggilan telepon untuk Anda, dengan ringkasan dan tindak lanjut setelah panggilan selesai. **Guna:** Urusan telepon yang memakan waktu diserahkan ke agen. **Cara pakai:** Atur siapa yang dijawab, berapa lama menunggu, siapa yang selalu Anda jawab sendiri, salam pembuka, dan instruksinya; atau minta agen menelepon seseorang.

- Mode standar: pengenalan suara → model chat Anda → sintesis suara, dengan model apa pun; mode realtime tersedia dengan penyedia suara realtime yang didukung. Hasilnya bergantung pada audio panggilan ponsel; di beberapa model pihak lain tidak mendengar suara agen.
- Tahan untuk bicara memakai pengenalan bawaan ponsel, belasan penyedia suara, atau paket suara offline.
- Transkripsi rekaman dan text-to-speech tersedia sebagai fitur media.

### Media: gambar, video, dan audio

**Apa:** Membuat dan mengedit gambar, video, dan audio, melihat gambar, mengambil bingkai video, dan menyimpan hasilnya. **Guna:** Poster, edit foto, video pendek dari foto, dan dokumen siap cetak dari satu perintah. **Cara pakai:** Beri perintah di chat dengan kunci penyedia media Anda sendiri, atau arahkan permintaan ke agen eksternal yang menghasilkan medianya lalu menyimpannya melalui ponsel.

### Memori, skill, dan knowledge

**Apa:** Agen mengingat preferensi dan cara kerja yang jelas Anda sampaikan, dan mengubah tugas yang selesai atau didemonstrasikan sekali menjadi skill yang bisa dipakai lagi. **Guna:** "Mulai sekarang kopi saya selalu kurang es" diingat seterusnya; tunjukkan sekali, agen belajar. **Cara pakai:** Katakan preferensinya, atau demonstrasikan tugasnya sekali.

- Memori hanya menyimpan preferensi dan cara yang jelas Anda sampaikan; Anda bisa melihat, mengedit, atau menghapusnya. Kata sandi, kode, dan nomor kartu hanya disimpan bila Anda memintanya.
- Pengetahuan penggunaan aplikasi dan situs bawaan membantu agen; skill cara-pakai bawaan mencakup antara lain menangani PDF, riset, pesan dan email, membuat mini-app, dan menulis skill.

### Ekstensi: MCP client dan plugin

**Apa:** Aplikasi bisa terhubung ke server MCP eksternal dan plugin. **Guna:** Menambah kemampuan agen, misalnya catatan dan repositori, dengan penyiapan terpandu dan daftar izin tool. **Cara pakai:** Tambahkan server MCP di pengaturan ekstensi dan setujui tool yang boleh dipakai.

### Direct Control lewat MCP

**Apa:** Sakelar **Direct Control** mengekspos 38 tool MCP agar agen AI eksternal mengendalikan ponsel secara langsung, tool demi tool, tanpa model internal dan tanpa API key di aplikasi. **Guna:** Agen Anda adalah otaknya, aplikasi ini tangannya; keputusan tiap langkah ada di agen Anda, eksekusi dan gerbang keamanannya di perangkat. **Cara pakai:** Nyalakan sakelar Direct Control di halaman Hubungkan AI, lalu hubungkan agen Anda ke alamat MCP dengan token akses.

- **Sesi:** `direct_open`, `direct_close`, `direct_status`
- **Membaca layar:** `phone_observe`, `phone_list_elements`, `phone_screenshot`, `phone_diagnose`, `phone_query`, `phone_find`, `phone_extract`, `phone_collect`, `phone_wait`, `phone_event`, `phone_dialog`
- **Aksi:** `phone_tap`, `phone_scroll`, `phone_swipe`, `phone_type_text`, `phone_clear_text`, `phone_back`, `phone_press_key`, `phone_gesture`, `phone_set_wheel`, `phone_run`, `phone_system_command`
- **Aplikasi:** `phone_list_apps`, `phone_launch_app`, `phone_take_user_app`, `phone_present_to_user`, `phone_app_after_task`, `phone_open_link`, `phone_share_text`
- **Batch dan chat:** `direct_batch`, `direct_inbox`, `direct_reply`, `direct_wait`, `direct_webhook_set`, `direct_webhook_clear`

Tool hanya terlihat saat sakelar Direct Control menyala. Langkah berisiko (pembayaran, SMS, panggilan, uninstall) tidak dapat disetujui melalui MCP.

### Batch perintah

**Apa:** `direct_batch` menjalankan urutan langkah yang dapat diprediksi dalam satu panggilan MCP. **Guna:** Satu kali baca, satu batch, satu verifikasi — tanpa membayar overhead koneksi di tiap langkah. **Cara pakai:** Agen eksternal mengirim daftar langkah; semuanya dieksekusi di perangkat dengan safety gate yang sama, lengkap dengan hasil per langkah dan tangkapan layar terakhir.

### Direct Chat

**Apa:** Halaman chat aplikasi menjadi tampilan depan untuk agen eksternal Anda, tanpa provider model. **Guna:** Beri perintah dan terima balasan di percakapan yang sama, termasuk perintah kontrol ponsel. **Cara pakai:** Ketik di chat; agen membaca kotak masuk dengan `direct_inbox` dan membalas dengan `direct_reply`, balasannya muncul di percakapan tersebut. Tombol berhenti membatalkan pesan yang menunggu.

### Pemberitahuan pesan seketika

**Apa:** Tiga cara agen eksternal dibangunkan saat pesan Direct Chat masuk, urutan rekomendasi: (1) **notifikasi push MCP** — agen yang menjaga koneksi MCP-nya tetap terbuka membuka stream `GET /mcp` dengan `Accept: text/event-stream` (membawa `Mcp-Session-Id` dari `initialize`), dan DroidDive mengirim notifikasi JSON-RPC `notifications/droiddive/direct_chat` saat itu juga, berisi `id`, `kind`, `conversation_id`, `created_at` tanpa isi pesan; agen lalu membaca `direct_inbox` dan membalas `direct_reply`. (2) **Webhook** HTTPS (bagian berikutnya). (3) **Loop `direct_wait`** — long-poll yang menahan panggilan sampai pesan masuk, lalu kembali seketika dengan isinya. **Guna:** Balasan Direct Chat otomatis tanpa menunggu dan tanpa polling berkala, untuk agen dengan kemampuan berbeda-beda. **Cara pakai:** Instruksi MCP saat agen terhubung sudah memerintahkan agen memilih salah satu cara ini; indikator “agen online” di chat dan halaman Hubungkan AI menunjukkan ada agen yang benar-benar menunggu (stream push terbuka, webhook terdaftar, atau loop berjalan), dan `direct_status` melaporkan jumlah stream push (`push_subscribers`). **Batas jujurnya:** push hanya sampai ke agen yang koneksinya sedang terbuka; agen yang offline atau menutup koneksinya tidak menerima apa pun dan tetap membutuhkan webhook, loop, atau relay.

### Balasan otomatis lewat webhook

**Apa:** Agen eksternal yang terhubung dapat mendaftarkan endpoint HTTPS-nya dengan `direct_webhook_set`; setiap pesan Direct Chat baru langsung di-POST ke endpoint itu sebagai JSON (`id`, `kind`, `text`, `conversation_id`, `created_at`). **Guna:** Balasan otomatis tanpa agen harus menjaga koneksi long-poll — ponsel yang membangunkan agen, agen menjawab dengan `direct_reply`. **Cara pakai:** Agen memanggil `direct_webhook_set` dengan `url` HTTPS dan `secret` opsional; bila secret diberikan, body ditandatangani HMAC-SHA256 pada header `X-DroidDive-Signature`. Token MCP tidak pernah dikirim ke webhook, redirect tidak diikuti, host privat/loopback ditolak, dan pengiriman diulang terbatas dengan jeda. Status webhook terlihat di halaman Hubungkan AI dan dapat dihapus dari sana atau dengan `direct_webhook_clear`. Agen tetap harus online dengan endpoint yang dapat dijangkau atau loop `direct_wait`; aplikasi tidak dapat membangunkan agen yang offline.

### Penyedia agen eksternal

**Apa:** Fondasi untuk mengarahkan permintaan yang berhubungan dengan model — vision, pembuatan/edit media, transkripsi, text-to-speech, ringkasan memori, dan mini-app berbasis AI — ke agen eksternal melalui kotak masuk yang sama, dengan agen sebagai mesinnya. **Guna:** Fitur model tanpa API key berbayar di aplikasi. **Cara pakai:** Fondasinya tersedia di versi ini; pengalihan otomatis penuh masih dalam pengembangan, jadi sebagian permintaan masih memerlukan agen eksternal yang aktif menunggu.

### MCP server untuk agen lain

**Apa:** Selain Direct Control, aplikasi bisa dipakai dari AI lain sebagai server MCP: agen eksternal menyerahkan tugas dalam satu kalimat dan agen internal mengerjakannya. **Guna:** AI di komputer atau produk AI lain bisa menyuruh ponsel bekerja. **Cara pakai:** Buka **Gunakan dari AI lain** dan hubungkan; AI tersebut berbicara ke aplikasi seperti Anda.

|  | Agen internal bermodel | Direct Control |
| --- | --- | --- |
| **Otak** | Model yang Anda hubungkan | Agen AI eksternal Anda |
| **API key di aplikasi** | Perlu, mengikuti tarif penyedia | Tidak perlu |
| **Layar** | Latar belakang | Latar belakang **atau** layar utama |
| **Kendali** | Tugas kalimat, model memutuskan tiap langkah | Tool langsung: agen memutuskan, perangkat mengeksekusi |

### Koneksi remote, USB, Wi-Fi, dan gateway

**Apa:** Beberapa jalan menghubungkan agen eksternal ke ponsel. **Guna:** Dari meja yang sama sampai dari mana pun. **Cara pakai:** Pilih di halaman Hubungkan AI.

- **Remote:** koneksi remote bawaan memberi alamat HTTPS `https://…ts.net/mcp` yang bisa dijangkau dari mana pun dengan akun jaringan pribadi Anda sendiri; alamatnya publik dan dipindai orang, tetapi permintaan tanpa token ditolak. Hanya perangkat arm64 yang menyertakannya.
- **USB:** lewat kabel dan penerusan port untuk pemakaian lokal.
- **Wi-Fi / VPN pribadi:** alamat jaringan lokal atau VPN saja, mati secara default; hanya untuk jaringan tepercaya.
- **Gateway sendiri:** relai HTTPS yang Anda host sendiri sebagai alternatif koneksi remote.

### Keamanan, token, dan konfirmasi di ponsel

**Apa:** Gerbang yang menjaga kendali tetap di tangan Anda. **Guna:** Agen tidak bisa menyetujui tindakan berisikonya sendiri. **Cara pakai:** Atur di pengaturan keamanan dan daftar aplikasi terlarang.

- Akses MCP dilindungi bearer token per klien; permintaan tanpa token yang benar ditolak. Jaga token seperti kata sandi, simpan hanya di penyimpanan kredensial aman, dan buat token baru bila yang lama mungkin terekspos.
- Direct Control mati secara default dan hanya mengekspos tool saat dinyalakan.
- Langkah berisiko (pembayaran, SMS, panggilan, uninstall) tidak bisa disetujui melalui MCP — persetujuan tetap di ponsel.
- Daftar aplikasi terlarang (misalnya aplikasi perbankan) dihormati sebelum layar dibaca atau disentuh, dan kolom kata sandi ditolak untuk pengetikan.
- Tidak ada server perantara proyek ini: yang Anda katakan dan isi layar hanya pergi ke penyedia model atau agen eksternal yang Anda atur; API key disimpan terenkripsi di ponsel; memori, percakapan, dan catatan berjalan tetap di perangkat.
- Mengoperasikan aplikasi dan situs pihak ketiga secara otomatis bisa melanggar ketentuan layanan mereka; gunakan penilaian Anda, jaga tempo tetap wajar, dan periksa hasil untuk hal penting.

### Kompatibilitas dan pemeriksaan mandiri

**Apa:** Pemeriksaan kompatibilitas bawaan yang menguji izin, helper, membuka aplikasi, membaca layar, tetap berjalan, layar Anda tidak terganggu, browser, sandbox, dan salinan aplikasi dalam waktu sekitar satu menit. **Guna:** Tahu persis apa yang berfungsi di ponsel Anda sebelum mulai. **Cara pakai:** Pengaturan › Kontrol HP › Pemeriksaan kompatibilitas.

## Panggil dari Mana Saja

| Dari | Caranya |
| --- | --- |
| **Chat di aplikasi** | Ketik atau tahan untuk bicara; agen internal bermodel mengerjakannya, atau Direct Chat meneruskannya ke agen eksternal Anda |
| **Kapsul melayang** | Di aplikasi apa pun, ketuk kapsul dan pilih **Tanya layar ini** |
| **Tekan lama tombol daya** | Setelah aplikasi menjadi asisten digital default, panggil dengan layar saat ini terlampir |
| **Panggilan telepon** | Menjawab dan melakukan panggilan, lalu menulis ringkasan dan tindak lanjut |
| **Agen AI eksternal** | Direct Control tool demi tool, atau serahkan tugas satu kalimat lewat MCP server |
| **Pesan dari aplikasi chat lain** | Kirim satu baris perintah dari aplikasi pesan yang didukung dan terima hasilnya di sana |

## Mulai dalam Tiga Langkah

1. **Install**: unduh artifact `DroidDive-arm64-v8a` dari GitHub Actions repo ini, ekstrak, lalu install APK-nya (perangkat arm64).
2. **Pilih otaknya**: hubungkan model di Pengaturan › Model dengan API key atau sign-in penyedia, **atau** lewati dan pakai Direct Control dengan agen eksternal Anda. Untuk chat, web, dan file saja, langkah berikutnya bisa dilewati.
3. **Aktifkan kontrol ponsel**: buka Pengaturan › Kontrol HP dan ikuti wizard-nya — pairing **wireless debugging** satu kali agar helper ponsel bisa berjalan dengan identitas shell (inilah yang memungkinkan layar virtual dan injeksi sentuhan tanpa root), aktifkan **Accessibility**, dan di ponsel Xiaomi/Redmi/POCO aktifkan juga **Debugging USB (Setelan keamanan)** di Opsi pengembang. Jalankan **Pemeriksaan kompatibilitas** untuk memastikan semuanya berfungsi.

Untuk Direct Control: di halaman **Hubungkan AI**, nyalakan sakelar **Direct Control**, aktifkan koneksi remote sampai alamat `https://…ts.net/mcp` muncul, lalu berikan alamat itu ke agen Anda dan masukkan token akses melalui penyimpanan kredensial aman agen tersebut. **Jangan pernah menempel token di chat, repo, atau log.**

Lalu coba katakan: "Setel alarm jam 9.40 dan 10.00 besok pagi", atau ketik "hallo" di Direct Chat dan lihat balasan agen Anda muncul di percakapan yang sama.

### Wireless debugging mati sendiri?

Android mematikannya saat Wi-Fi berubah atau ponsel restart. Dengan izin Anda, aplikasi menyalakannya lagi sendiri; helper yang sudah berjalan bekerja lokal dan tidak membutuhkan Wi-Fi. Bila tetap tidak bisa terhubung, kembali ke wizard kontrol ponsel dan pairing lagi. Sebagian sistem ponsel tidak menyediakan wireless debugging; helper bisa dimulai dari komputer lewat USB sebagai gantinya.

## Ponsel yang Didukung

|  | Syarat |
| --- | --- |
| Chat, web, file | Android 10 atau lebih baru |
| Mengoperasikan aplikasi ponsel | Android 12 atau lebih baru; **Android 14+ direkomendasikan** agar layar virtual punya fokus sendiri dan tidak mengganggu pengetikan di layar utama |
| Sandbox Linux | Perangkat arm64 |
| Panggilan AI | Bergantung pada audio panggilan ponsel; di beberapa model pihak lain tidak mendengar suara agen |

Di Android di bawah 14, layar utama dapat kehilangan fokus input sesaat saat agen bekerja di latar belakang; semuanya tetap berfungsi. Antarmuka tersedia dalam banyak bahasa termasuk Bahasa Indonesia, mengikuti bahasa sistem, dan bisa diganti di Pengaturan › Bahasa & tampilan.

## Cara Kerja

```
Anda ──► chat / kapsul / panggilan ──► agen internal ──► model pilihan Anda
                                            │
Agen AI eksternal ── MCP + token ──► Direct Control ───┤
                                            ▼
                        layar virtual background / layar utama
                        browser bawaan · sandbox · data ponsel
                        mini-app · panggilan · memori & skill
```

Helper ponsel dimulai lewat wireless debugging (pairing satu kali) dan membuka aplikasi di layar virtual terpisah; struktur UI dibaca, tangkapan layar dipakai bila belum cukup, lalu langkah berikutnya diputuskan oleh model atau agen eksternal Anda. Di Direct Control, agen membuka sesi dengan `direct_open` (mode `background` atau `main`), membaca layar sekali, merencanakan urutan langkah, mengeksekusinya — idealnya sebagai satu `direct_batch` — memverifikasi keadaan akhir, lalu menutup sesi dengan `direct_close`. Semua langkah melewati safety gate yang sama di perangkat.

## Roadmap

Fitur berikut **belum ada** di versi ini dan direncanakan, bukan dijanjikan:

- Panel melayang di atas aplikasi lain (panel belajar, browser, dan kamera depan) dengan pemblokiran iklan bawaan.
- OCR langsung sebagai target sentuh untuk layar canvas dan game.
- Route memory: alur multi-langkah terverifikasi yang disimpan dan diputar ulang di perangkat.
- Future tap, prediksi rencana cabang, dan dispatch perintah sederhana di perangkat.
- Streaming bingkai langsung FPS tinggi, stroke engine untuk menggambar dan menulis tangan.
- Mode privasi satu ketuk, kuota tangkapan layar teraudit, dan gerbang protokol tambahan.
- Pengalihan otomatis penuh permintaan model ke penyedia agen eksternal.
- Ekspansi tool Direct Control ke web, file/sandbox, data ponsel, mini-app, memori, dan skill.

## Build

Build rilis berjalan di GitHub Actions (`.github/workflows/droiddive-apk.yml`) dan menghasilkan artifact `DroidDive-arm64-v8a`. Signing memakai keystore proyek dari Actions secret; tidak ada kredensial signing di dalam repo.

## Menghubungkan agen Anda

Pengguna baru cukup menghubungkan agen AI-nya ke DroidDive sebagai server MCP (alamat dan token ada di halaman Hubungkan AI), lalu menyalakan **Direct Control**. Agen tidak perlu diberi tahu apa-apa lagi: saat terhubung, DroidDive mengirim **instruksi MCP** lengkap pada respons `initialize` — DroidDive itu apa (agen AI + alternatif Skydive untuk ponsel), alur kontrol background/layar utama (`direct_status` → `direct_open` → `phone_observe` → aksi → verifikasi → `direct_close`, `direct_batch` untuk urutan yang bisa diprediksi), aturan keamanan (`app_in_use_by_user`, `user_took_over`, `confirmation_required`, mode layar utama hanya atas permintaan Anda), dan kewajiban membalas Direct Chat otomatis dengan salah satu dari tiga cara bangun selama terhubung: membuka stream notifikasi push MCP (`GET /mcp`, `Accept: text/event-stream`) bila koneksinya persisten, mendaftarkan webhook dengan `direct_webhook_set`, atau menjaga loop `direct_wait` → `direct_reply`, tanpa menunggu Anda menyuruhnya mengecek pesan. Deskripsi tiap tool kunci juga memandu langkah berikutnya.

Sebagai **cadangan saja** — untuk agen yang mengabaikan instruksi MCP — halaman Hubungkan AI menyediakan tombol **Salin prompt untuk agen**: prompt siap tempel berisi alamat MCP, penjelasan DroidDive, kewajiban push/webhook/loop `direct_wait`, cara kontrol, dan aturan keamanan. Alur normal tidak membutuhkannya.

Batas jujurnya: aplikasi tidak bisa memaksa agen yang mengabaikan instruksi MCP atau yang sedang offline; pesan Direct Chat menunggu di inbox sampai agen terhubung dan menjalankan push/webhook/loop-nya. Indikator “agen online” menunjukkan apakah ada agen yang benar-benar menunggu.

## Ucapan Terima Kasih

Proyek ini tidak dibangun dari awal, melainkan dibangun di atas proyek-proyek open source yang sudah ada. Terima kasih kepada:

- **[Mika](https://github.com/wangzan101/Mika)** oleh wangzan101 (Apache-2.0) — basis aplikasi ini: agen internal, model dan penyedia, layar virtual background, helper ponsel, browser, sandbox, mini-app, panggilan, memori, dan infrastruktur MCP-nya.
- **[Reflex](https://github.com/Rafiul0008/muse-reflex)** (MIT) — inspirasi untuk mode layar utama, pengaman sentuh berhenti, indikator kendali aktif, dan pola kendali cepat berbasis batch.

Atribusi dan teks lisensi proyek-proyek tersebut dipertahankan di `NOTICE` dan `LICENSES/`.

## Lisensi

DroidDive berlisensi **GPL-3.0-only** — lihat `LICENSE`. Kode tambahan proyek ini (Direct Control, Direct Chat, `direct_wait`, mode layar utama, dan dokumentasi) dirilis di bawah GPL-3.0: siapa pun yang memodifikasi dan menyebarkannya wajib menyertakan source code-nya.

DroidDive berbasis Mika oleh wangzan101, yang berlisensi Apache-2.0; teks lisensi Apache-2.0 dipertahankan di `LICENSES/Apache-2.0.txt` dan atribusi upstream di `NOTICE`. Karya turunan gabungan DroidDive didistribusikan di bawah GPL-3.0, dengan pemberitahuan Apache-2.0 upstream tetap dipertahankan.
