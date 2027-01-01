# Planning: Rebrand UI DroidDive — Lepas dari Tampilan Mika

Tanggal: 2027-01-01 · Status: MENUNGGU PILIHAN ARAH LAYOUT DARI ARIF
Skill utama: Superpowers (desain → rencana tertulis → langkah kecil → verifikasi → review diff).
Skill pendukung tepat sasaran: Unslop + UI/UX Pro Max + mobile UI design (tampilan), Android APK Build (build CI arm64).

## 1. Tujuan

1. Semua kalimat di tampilan aplikasi yang masih menyebut "Mika" diganti jadi DroidDive, termasuk halaman Tentang (About).
2. Tampilan keseluruhan APK tidak lagi mengikuti Mika: layout, navigasi, kartu, chat, pengaturan, dan kapsul punya wajah DroidDive sendiri.
3. Fitur tetap sama persis. Ini rebrand tampilan, bukan perubahan fungsi.

## 2. Batas keras (tidak boleh dilanggar)

- DILARANG mengubah: logika fitur, tool Direct Control (36 tool), MCP, data/database, permission, alur tugas agen, keamanan/konfirmasi, package `com.droiddive.id`, signing key.
- Yang boleh diubah: teks UI, tema/warna, ikon, layout visual, susunan komponen, navigasi visual (tujuan layar sama), animasi ringan.
- Atribusi wajib TIDAK dihapus: `NOTICE`, `LICENSE`, `LICENSES/Apache-2.0.txt`, dan ucapan terima kasih di README tetap menyebut Mika sebagai proyek asal (kewajiban Apache-2.0). Yang diganti hanya teks yang tampil ke pengguna sebagai identitas aplikasi.
- Nama internal kode (namespace `com.wangzan101.mika`, nama kelas/file) TIDAK diubah: tidak terlihat pengguna, dan mengubahnya berisiko merusak fitur tanpa manfaat.
- Kerja di branch `ui/droiddive-bw-logo` (sudah ada logo kepala robot hitam putih + tema B/W, menunggu test Arif), langkah kecil, satu layar per commit, build hijau tiap langkah, merge ke `main` hanya setelah Arif test dan setuju.

## 3. Hasil audit teks "Mika" (2027-01-01)

Sumber audit: salinan kode basis yang sama dengan repo. Teks UI ada di `app/src/main/res/values*/strings*.xml`.

- Sekitar **778 kemunculan** kata Mika di `values/` + `values-in/` saja (belum bahasa lain). Ini bukan ganti satu-dua kalimat; perlu sapuan terencana per file.
- File teks terbanyak (values/): `strings_phone.xml` 52, `strings_models.xml` 25, `strings_chat.xml` 16, `strings_task.xml` 14, `strings_status.xml` 13, `strings_mcp.xml` 13, `strings_settings.xml` 12, `strings_selfcheck.xml` 12, `strings_teach.xml` 10, `strings_miniapp.xml` 10, `strings_about.xml` 10, `strings.xml` 10, `strings_browser.xml` 9.
- Contoh di halaman Tentang yang wajib diganti: "Mika tidak punya server sendiri…" → "DroidDive tidak punya server sendiri…"; "Versi baru Mika siap" → "Versi baru DroidDive siap"; "izinkan Mika menginstal aplikasi tidak dikenal" → DroidDive; ajakan grup WeChat menyebut Mika → diganti/dihapus karena itu komunitas upstream.
- Kategori teks:
  1. **Identitas aplikasi** (mayoritas): "Mika" sebagai nama aplikasi → "DroidDive". Aman, mekanis.
  2. **Komunitas/tautan upstream** (grup WeChat, halaman rilis Mika, update dari repo Mika): harus diarahkan ke DroidDive atau dihapus dari UI. Update check sudah menunjuk repo DroidDive sejak Tahap 1; teksnya menyusul.
  3. **Lisensi di dalam aplikasi** (`licenses_note_mika`, `licenses_gpl_source_offer`, `licenses_runtime_note`): kalimatnya disesuaikan jadi DroidDive, TAPI atribusi Mika sebagai basis tetap ditulis jelas di halaman lisensi. Ini kewajiban, bukan pilihan.
  4. **Nama perintah internal** (perintah `mika` di sandbox, nama file `mika-<versi>-gpl-sources.tar.gz`): ini menyentuh fungsi/file. TIDAK diubah di fase teks; dicatat sebagai keputusan terpisah karena bisa merusak skill/skrip yang sudah ada.
- Bahasa lain (values-ar, values-es, values-fa, values-zh, dll): sapuan yang sama, atau dibiarkan dan jatuh ke bahasa Inggris/Indonesia. Keputusan Arif: sapu semua atau fokus ID+EN dulu. Rekomendasi: ID+EN dulu (yang dipakai Arif), bahasa lain menyusul mekanis.

## 4. Peta layar yang masih terasa Mika

Modul UI saat ini (semua warisan Mika): `chat`, `settings`, `about`, `capsule` (kapsul melayang), `browser`, `calls`, `files`, `memory`, `miniapp`, `mcp` (Connect AI), `device` (phone control), `selfcheck`, `assistant`, `backup`, `plugin`, `proactive`, `channel`, `discord`.

Yang paling terasa Mika dan prioritas diubah:
1. **Chat / layar utama** — wajah aplikasi, bubble, composer, header.
2. **Pengaturan** — daftar menu dan kartu pengaturan.
3. **Tentang** — teks + susunan.
4. **Kapsul melayang** — bentuk dan warna kapsul di atas aplikasi lain.
5. **Connect AI / Direct Control** — halaman khas kita, harus terasa DroidDive.
6. Sisanya (browser, files, memory, miniapp, calls, selfcheck): tema B/W + komponen kartu/tombol baru menyapu semuanya tanpa mengubah alur.

## 5. Arah desain DroidDive

- Identitas: kepala robot saja, transparan, hitam putih simpel (sudah dipilih Arif, sudah dibangun di branch).
- Palet: hitam `#000`, putih `#FFF`, abu-abu untuk lapisan dan garis. Tanpa gradien ramai. Warna status (sukses/peringatan/error) dipertahankan demi makna keamanan.
- Tipografi: satu keluarga font sistem, judul tegas, isi lega. Spacing konsisten 4/8/16/24. Sudut kartu membulat sedang, garis tipis abu-abu, bayangan minimal (Unslop: buang pola generik).
- Target sentuh minimal 48dp, kontras teks minimal 4.5:1 (UI/UX Pro Max).
- Logo robot dipakai sebagai penanda: header, keadaan kosong (empty state), splash, ikon notifikasi. Bukan hiasan di semua tempat.

## 6. Pilihan arah layout (Arif memilih satu)

### Arah A — "Konsol" (rekomendasi)
Layar utama berupa konsol kendali: header hitam dengan logo robot + status (model/Direct Control/helper) sebagai chip, daftar percakapan sebagai kartu garis tipis, tombol aksi besar hitam di bawah. Pengaturan jadi daftar seksi berlabel huruf kapital kecil. Terasa seperti alat kendali, beda total dari Mika yang terasa aplikasi chat biasa. Risiko: sedang, layout chat berubah paling banyak.

### Arah B — "Chat bersih"
Tetap berpusat chat, tapi bubble hitam/putih tegas, composer kotak garis, header minimal logo+nama, pengaturan kartu datar. Paling aman dan cepat, tapi kemiripan struktur dengan Mika masih terasa. Risiko: rendah.

### Arah C — "Dua mode"
Layar utama dibagi dua kartu besar setara: "Agen Internal" dan "Direct Control", sesuai dua cara kerja DroidDive, chat di bawahnya. Paling khas DroidDive dan menjual fitur kita, tapi perubahan navigasi paling besar. Risiko: paling tinggi, perlu test paling teliti.

Rekomendasi: **Arah A**. Beda jelas dari Mika, cocok dengan identitas hitam putih robot, dan perubahan terkumpul di layar utama + pengaturan tanpa menyentuh alur fitur lain.

## 7. Urutan langkah kecil (setelah Arif memilih arah)

0. Arif test build logo/UI B/W yang sudah ada di branch. Merge atau perbaiki dulu. (Prasyarat)
1. Sapuan teks ID+EN: ganti identitas Mika → DroidDive per file strings, satu commit per kelompok file. Verifikasi: grep bersih di values/ + values-in/ kecuali kategori lisensi/internal yang disengaja.
2. Halaman Tentang + lisensi dalam aplikasi: teks DroidDive, atribusi basis tetap ada.
3. Token desain: warna, tipografi, spacing, bentuk kartu/tombol/chip sebagai satu sumber tema.
4. Layar utama/chat sesuai arah terpilih.
5. Pengaturan + Connect AI/Direct Control.
6. Kapsul melayang + notifikasi + splash.
7. Sapuan komponen ke layar sisa (browser, files, memory, miniapp, calls, selfcheck, dll) lewat tema/komponen bersama, bukan edit satu-satu.
8. Bahasa lain (opsional, keputusan Arif).
9. Audit akhir + merge ke main setelah test Arif lolos.

## 8. Verifikasi tiap langkah

- Build GitHub Actions hijau, artifact arm64 saja, link halaman artifact untuk Arif.
- Checklist fitur tetap: chat agen, Direct Chat, switch Direct Control, phone control/helper, Connect AI, model/penyedia, browser, mini-app, pengaturan. Semua harus bisa dibuka dan berfungsi seperti sebelum.
- Audit diff: hanya file teks/tema/layout visual. File logika yang tersentuh harus dijelaskan satu-satu atau dibatalkan.
- Screenshot test Arif per layar utama sebelum lanjut langkah berikutnya.
- Grep "Mika" di teks UI ID+EN = bersih kecuali daftar pengecualian tertulis.

## 9. Risiko dan rollback

- Risiko terbesar: layout chat/pengaturan menyentuh file yang juga berisi logika. Mitigasi: ubah hanya nilai visual, review diff baris per baris, satu layar per commit.
- Teks dengan placeholder (`%1$s`) tidak boleh rusak saat sapuan. Mitigasi: sapuan per file + build hijau + cek string yang berplaceholder manual.
- Rollback: tiap langkah satu commit di branch; langkah yang bermasalah di-revert tanpa membatalkan langkah lain. `main` tidak tersentuh sampai Arif menyetujui merge.
- Install-over: package dan signing key sama, data/pairing/token Arif tetap. versionCode dinaikkan tiap build test agar Android menerima update.

## 10. Kriteria selesai

- Tidak ada kata Mika di tampilan aplikasi (ID+EN) kecuali atribusi lisensi yang wajib.
- Layar utama, chat, pengaturan, Tentang, kapsul, dan Connect AI terasa DroidDive, bukan Mika.
- Semua fitur di checklist berfungsi sama seperti sebelum rebrand, dibuktikan test Arif.
- Build hijau di `main` setelah merge yang disetujui Arif.

## 11. Pembaruan aplikasi harus mengarah ke DroidDive (tambahan Arif)

Keadaan sekarang, terverifikasi di kode branch `ui/droiddive-bw-logo`, file `about/MikaLinks.kt`:

- **Sudah benar:** `LATEST_RELEASE_API = https://api.github.com/repos/arifrenggy/droiddive/releases/latest` — cek update otomatis sudah ke repo DroidDive, bukan upstream. Ini warisan perbaikan Tahap 1 yang diteruskan saat repo DroidDive dibuat.
- **Masih ke Mika/upstream:** `REPO = https://github.com/wangzan101/Mika`, dan turunannya `README`, `RELEASES` (halaman rilis), `NEW_ISSUE`, plus `X = https://x.com/wangzan101`. Artinya tombol/link di halaman Tentang yang membuka repo, rilis, atau laporan masalah masih membawa pengguna ke Mika.
- Teks update di `strings_about.xml` juga masih menyebut Mika ("Versi baru Mika siap", dll), masuk sapuan teks langkah 1-2.

Rencana perbaikan (langkah 2b, bersama halaman Tentang):

1. `REPO` → `https://github.com/arifrenggy/droiddive`; `README`/`RELEASES`/`NEW_ISSUE` mengikuti otomatis karena turunan `REPO`.
2. Link X upstream dihapus dari UI atau diganti bila DroidDive punya akun sendiri. Keputusan Arif.
3. Pastikan tombol "Periksa pembaruan" dan unduhan update hanya memakai `LATEST_RELEASE_API` DroidDive; tidak ada mirror/URL unduhan upstream yang tersisa (`UpdateMirrors.kt` diaudit, mirror generik boleh, alamat rilis harus DroidDive).
4. Syarat rilis: agar cek update benar-benar menemukan versi baru, repo DroidDive harus menerbitkan GitHub Release dengan APK arm64 terlampir dan versionCode naik. Selama belum ada Release, cek update akan menjawab tidak ada versi baru — itu perilaku benar, bukan error. Keputusan Arif kapan rilis pertama diterbitkan.
5. Verifikasi: grep `wangzan101` di kode UI hanya boleh tersisa di atribusi lisensi; test tombol Tentang dan Periksa pembaruan di HP Arif membuka repo DroidDive.
