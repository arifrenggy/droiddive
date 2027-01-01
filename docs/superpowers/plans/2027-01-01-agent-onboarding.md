# Onboarding agen baru DroidDive

Masalah: pengguna baru menghubungkan agennya; agen hanya melihat deskripsi tool,
belum tentu tahu DroidDive itu apa, cara kontrol, dan kewajiban membalas Direct Chat.

Langkah kecil:
1. MCP initialize instructions lengkap (identitas, mode, alur, Direct Chat wajib
   loop direct_wait atau webhook, keamanan) + serverInfo DroidDive.
2. Deskripsi tool kunci memandu langkah berikutnya.
3. UI Connect AI: tombol Salin prompt untuk agen (prompt mandiri EN/ID berisi
   alamat/token yang memang sudah ditampilkan untuk disalin user).
4. README: Menghubungkan agen Anda + contoh prompt, sebelum Ucapan Terima Kasih.
5. versionCode 4, build arm64 hijau, audit diff. Fitur lama tidak dihapus/diubah logikanya.
Batas: agen yang mengabaikan instructions tetap tidak otomatis; aplikasi tidak bisa memaksa.
