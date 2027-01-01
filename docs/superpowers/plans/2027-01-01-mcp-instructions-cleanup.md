# Bersihkan instruksi MCP lama

Tanggal: 2027-01-01. Branch: ui/droiddive-bw-logo. VersionName 0.0.1, versionCode 5 -> 6.

## Temuan
Instructions initialize diawali paragraf lama Mika/mika_send; bagian DroidDive Direct Control baru menyusul saat switch ON. Saat OFF hanya instruksi lama + 3 tool bawaan.

## Rencana
1. Identitas DroidDive selalu di awal instructions: agen AI + alternatif Skydive, dua cara kerja setara (agen internal model pilihan pengguna; Direct Control agen eksternal tanpa model internal).
2. Bagian agen internal ditulis ulang sebagai DroidDive. Nama tool mika_send/mika_read/mika_file dipertahankan sebagai nama legacy agar klien lama tidak patah; instruksi dan deskripsi menjelaskan itu tool agen internal DroidDive.
3. Bagian Direct Control lengkap tetap. Saat OFF, instruksi menjelaskan pengguna perlu menyalakan Direct Control di Connect AI untuk tool direct_*/phone_*.
4. Grep sisa Mika di instructions/deskripsi MCP; atribusi lisensi tidak disentuh.
5. Build hijau GitHub Actions arm64, ukur APK, audit diff fitur tidak berubah. Tidak merge ke main.
