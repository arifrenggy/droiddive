# Rencana Logo + UI Hitam Putih DroidDive

Metode utama: Superpowers (desain disetujui, rencana tertulis, langkah kecil,
verifikasi, review diff sebelum selesai). Skill desain (Unslop, UI/UX Pro Max,
mobile UI) hanya untuk tampilan. Skill Android untuk build CI.

## Desain disetujui
- Logo B: kepala robot saja, sisanya transparan, hitam putih, vektor.
- UI hitam putih simpel, kontras tinggi, tanpa gradien ramai.

## Aturan anti-rusak
- Hanya lapisan tampilan: ikon, tema warna, latar jendela/splash.
- Dilarang mengubah logika fitur, tool Direct, MCP, data, navigasi, permission.
- Warna status keamanan (sukses/peringatan/error) dipertahankan agar makna tidak hilang.
- Pilihan aksen warna pengguna tetap berfungsi; bawaan menjadi hitam putih.
- Logo kustom pilihan pengguna di dalam aplikasi tidak disentuh.

## Checklist fitur (harus tetap)
- [ ] Chat agen internal dan model/penyedia
- [ ] Direct Control + Direct Chat + direct_wait
- [ ] Kontrol ponsel background dan layar utama
- [ ] Browser, sandbox, mini-app, data ponsel, media, memori
- [ ] Koneksi remote dan token

## Langkah
1. Logo vektor + adaptive icon + ikon notifikasi.
2. Palet bawaan hitam putih (nilai warna saja).
3. Latar jendela putih/hitam.
4. Audit diff: tidak ada file logika tersentuh.
5. Build GitHub Actions hijau, artifact arm64.
