# Rencana: rampingkan APK (R8 + kompresi + rootfs unduhan)

Tanggal: 2027-01-01. Branch: ui/droiddive-bw-logo. versionName tetap 0.0.1, versionCode 4 -> 5.

## Audit terukur sebelumnya
APK 167,36 MB: rootfs sandbox 60,66 MB, dex 61,67 MB mentah tanpa R8/kompresi,
resources.arsc 8,23 MB mentah, native arm64 30,77 MB terkompresi.

## Langkah kecil per commit
1. Rencana ini.
2. Workflow: terbitkan rootfs.tar.xz yang sama persis sebagai asset GitHub Release
   tag rootfs-<versi> (idempoten), ukur ukuran APK + komponen di log CI.
   Dispatch sekali untuk membuat release sebelum rootfs keluar dari repo.
3. R8 release: isMinifyEnabled + isShrinkResources + proguard-rules.pro
   (serialization, JNI sherpa-onnx/WebRTC/ML Kit/Tesseract/Shizuku, JavascriptInterface,
   enum/Parcelable), kompresi dex (packaging.dex.useLegacyPackaging).
4. Rootfs unduhan: keluarkan assets/runtime/rootfs.tar.xz dari APK; unduh saat sandbox
   pertama dipakai atau tombol di Pengaturan, verifikasi SHA-256 tertanam, progres,
   pesan offline/gagal + retry, simpan di penyimpanan aplikasi, ekstrak seperti sebelumnya.
   Startup tidak mengunduh diam-diam. Self-check melaporkan belum diunduh (partial).
5. README jujur: sandbox butuh unduhan pertama ~61 MB. versionCode 5.

## Verifikasi
Build hijau GitHub Actions, artifact arm64 saja, ukuran APK baru terukur di log CI
dibandingkan 167,36 MB. Audit diff: tidak ada fitur dihapus.

## Risiko / wajib uji di HP
Chat/model, Direct Control background + layar utama, Direct Chat, Connect AI,
sandbox setelah unduh, suara offline/OCR, panggilan/WebRTC. R8 bisa mematahkan
reflection/JNI yang tidak ter-keep; kegagalan unduhan harus jelas dan bisa diulang.
