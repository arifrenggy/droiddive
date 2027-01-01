package com.wangzan101.mika.cap.sandbox

import com.wangzan101.mika.R
import com.wangzan101.mika.i18n.tr
import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Rootfs sandbox tidak lagi di dalam APK (hemat ~61 MB): diunduh sekali dari
 * asset GitHub Release resmi proyek saat sandbox pertama dipakai, diverifikasi
 * SHA-256 tertanam di [BundledRuntime], lalu disimpan di penyimpanan aplikasi.
 * Gagal/offline -> [IOException] dengan pesan jelas; pemanggil bisa retry.
 */
object RootfsDownload {
    fun file(context: Context): File =
        File(File(context.filesDir, "sandbox-runtime"), "rootfs-${BundledRuntime.VERSION}.tar.xz")

    fun isDownloaded(context: Context): Boolean {
        val f = file(context)
        return f.isFile && f.length() == BundledRuntime.BYTES
    }

    /** Buka rootfs, unduh dulu bila belum ada. [onProgress] persen 0-100 selama unduh. */
    fun open(context: Context, onProgress: (Int) -> Unit = {}): InputStream {
        val f = file(context)
        if (!isDownloaded(context)) download(context, onProgress)
        return FileInputStream(f)
    }

    @Synchronized
    fun download(context: Context, onProgress: (Int) -> Unit = {}) {
        if (isDownloaded(context)) return
        val dest = file(context)
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        try {
            val conn = (URL(BundledRuntime.DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DroidDive")
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException(tr(R.string.install_download_failed, "HTTP $code"))
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (done > BundledRuntime.BYTES) throw IOException(tr(R.string.install_download_failed, "size"))
                        onProgress((done * 100 / BundledRuntime.BYTES).toInt().coerceIn(0, 100))
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (done != BundledRuntime.BYTES || actual != BundledRuntime.SHA256) {
                throw IOException(tr(R.string.install_checksum))
            }
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            onProgress(100)
        } catch (e: IOException) {
            part.delete()
            // Pesan unduhan yang sudah jelas diteruskan; error jaringan mentah dibungkus.
            if (e.message?.contains(tr(R.string.install_download_failed, "")) == true ||
                e.message == tr(R.string.install_checksum)
            ) throw e
            throw IOException(tr(R.string.install_download_failed, e.message ?: e.javaClass.simpleName), e)
        }
    }
}
