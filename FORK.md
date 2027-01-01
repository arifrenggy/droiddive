# DroidDive — asal-usul proyek

DroidDive dibangun di atas proyek open source yang sudah ada, terutama
[Mika](https://github.com/wangzan101/Mika) (Apache-2.0; teks lisensinya di
`LICENSES/Apache-2.0.txt` dan atribusi upstream di `NOTICE`), dengan inspirasi
mode layar utama dan panel dari
[Reflex](https://github.com/Rafiul0008/muse-reflex) (MIT).

Di atas basis tersebut, DroidDive menambahkan Direct Control (kendali MCP tanpa
model internal), Direct Chat dengan `direct_wait`, mode background + layar utama,
dan fondasi External Agent Provider (penyedia agen eksternal). Versi 0.0.1 memakai package `com.droiddive.id`.

Namespace kode internal tetap `com.wangzan101.mika` demi diff kecil terhadap
upstream; provider authorities mengikuti `${applicationId}` sehingga tidak
bentrok dengan aplikasi basisnya.

Lisensi proyek DroidDive adalah GPL-3.0-only (`LICENSE`); bagian basis Mika
tetap Apache-2.0 dengan atribusi upstream dipertahankan.
