# Audit Reflex + Freefall untuk DroidDive (2027-01-01)

Prinsip: hanya Skydive + suara live. Tolak chat/Direct Chat/telepon/proot/browser
bawaan (termasuk Browser Panel + adblock)/mini-app/media internal/multi-brain/shell mentah.
Lisensi terverifikasi: Reflex MIT, Freefall MIT; komponen pihak ketiga tetap dicek
sebelum menyalin kode/aset. Implementasi tahap ini ditulis sendiri dari pola perilaku.

## Diambil tahap ini (versionCode 14)
- Privacy Mode per sesi (`direct_privacy`): blokir screenshot + baca elemen, mati otomatis saat sesi tutup.
- Kuota screenshot 20/10 menit + audit lokal tanpa isi layar (`direct-audit.log`).
- Subtitle pill `direct_say`, label tinta `direct_annotate`, ripple ketuk agen di layar utama.
- `direct_status` melaporkan privacy_mode + pemakaian kuota.

## Diambil tahap berikut
OCR target bernomor, batch ber-assertion/diff, future tap, fast dispatch whitelist,
watchdog/boot receiver, route memory berpersetujuan, HUD tekan-bicara melayang,
diagnostik penolakan beralasan, checklist kesehatan.

## Ditunda
Prediksi spekulatif, live frame, stroke, kamera depan, Shizuku, panel Study/Panel 3,
asisten default/headphone, akses notifikasi, allow-while-locked, Wear OS/TV.

## Ditolak
Browser Panel + adblock, bubble chat, brain selector, shell mentah, all-files default,
Portal fallback, dikte teks di HUD.

## Tahap berikut dibangun (versionCode 15)
Kelompok kecepatan/andalan + HUD penuh, satu build hijau, README diperbarui di tahap yang sama:
- OCR target bernomor (`direct_ocr_targets` + `direct_tap_target`), ML Kit lokal, hormati Privacy Mode + kuota screenshot.
- `direct_batch` ber-assertion per langkah (`expect`) + diff elemen sebelum/sesudah (`diff:true`).
- Future tap (`direct_future_tap`, maks 30 dtk, batal saat sesi tutup).
- Fast dispatch whitelist (`direct_fast`: observe/home/back/recents/notifications/launch).
- Route memory berpersetujuan (`direct_route` remember/list/forget/run; simpan hanya saat diminta eksplisit).
- Diagnostik penolakan (penolakan terakhir + petunjuk) + checklist kesehatan (`direct_health`).
- Chime (`direct_chime` done/error/attention).
- Watchdog: boot/package-replaced sudah memulihkan helper+MCP; ditambah pemeriksaan berkala MCP aktif yang gagal -> coba hidupkan lagi.
- HUD Freefall penuh: overlay dua jendela click-through, kotak+label tinta di titik persis, ripple cincin di titik ketuk.
