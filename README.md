# DroidDive

Proyek Arif (Renggy): aplikasi Android yang memberi Muse kendali langsung atas HP,
tanpa model internal dan tanpa API key berbayar di dalam aplikasi.

**Versi 0.0.1** — titik awal proyek sendiri, hasil kawin silang Mika + Reflex +
fitur Direct Control yang dibangun bertahap.

## Fitur

- **Direct Control (35+ tool MCP)**: Muse mengendalikan HP langsung lewat MCP —
  baca layar dengan ref elemen, tap, scroll, swipe, ketik, screenshot, buka aplikasi.
- **Dua mode layar**: background (layar virtual, layar utama bebas dipakai) dan
  layar utama (Muse menggerakkan layar langsung untuk panduan, chip indikator
  tampil, sentuhan pengguna menghentikan Muse).
- **direct_batch**: urutan perintah dalam satu panggilan, dieksekusi di HP lewat
  safety gate yang sama.
- **Direct Chat**: chat di aplikasi langsung ke Muse tanpa provider/model.
  Pesan masuk kotak masuk persisten; Muse membaca dengan `direct_inbox`,
  menunggu seketika dengan `direct_wait` (long-poll, bukan polling berkala),
  dan membalas dengan `direct_reply`.
- **Fondasi Muse provider**: permintaan vision/media/agent/transcribe/tts/
  summary/miniapp diarahkan ke Muse lewat kotak masuk yang sama.
- Seluruh fitur upstream Mika tetap ada; model internal menjadi opsional.

## Basis dan atribusi

DroidDive berbasis **Mika** oleh wangzan101 (https://github.com/wangzan101/Mika),
berlisensi Apache-2.0 — teksnya di `LICENSES/Apache-2.0.txt` dan atribusi
upstream dipertahankan di `NOTICE`.
Inspirasi mode layar utama dan panel dari Muse Reflex. Namespace kode internal
sengaja tetap `com.wangzan101.mika` demi diff kecil terhadap upstream;
`applicationId` DroidDive adalah `com.droiddive.id`.

## Build

Build rilis lewat GitHub Actions (`.github/workflows/droiddive-apk.yml`),
artifact `DroidDive-arm64-v8a` untuk HP arm64. Signing memakai keystore proyek
dari Actions secret, tidak ada di repo.

## Lisensi

DroidDive berlisensi **GPL-3.0-only** — lihat `LICENSE`. Kode tambahan proyek
ini (Direct Control, Direct Chat, `direct_wait`, mode layar utama, rename,
workflow, dan dokumentasi) dirilis di bawah GPL-3.0.

DroidDive berbasis Mika oleh wangzan101, yang berlisensi Apache-2.0; teks
lisensi Apache-2.0 dipertahankan di `LICENSES/Apache-2.0.txt` dan atribusi
upstream di `NOTICE`. Karya turunan gabungan DroidDive didistribusikan di
bawah GPL-3.0, dengan pemberitahuan Apache-2.0 upstream tetap dipertahankan.
