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
