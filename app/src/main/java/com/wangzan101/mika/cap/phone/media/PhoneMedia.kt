package com.wangzan101.mika.cap.phone.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.nio.ByteBuffer
import kotlin.math.max

/** A file another app may read: content URI plus MIME type. */
class ShareableFile(val uri: Uri, val mime: String)

/** True when a captured frame is almost entirely black (protected window). */
fun isMostlyBlack(img: ByteArray): Boolean {
    val bmp = BitmapFactory.decodeByteArray(img, 0, img.size) ?: return false
    try {
        val sx = max(1, bmp.width / 64); val sy = max(1, bmp.height / 64)
        var total = 0; var black = 0
        for (y in 0 until bmp.height step sy) for (x in 0 until bmp.width step sx) {
            total++
            val c = bmp.getPixel(x, y)
            val luma = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
            if (luma < 16) black++
        }
        return black >= total * 0.98
    } finally { bmp.recycle() }
}

/** Copy an ImageReader RGBA frame into a stride-sized bitmap, padding a short last row. */
fun copyStridedFrame(target: Bitmap, src: ByteBuffer, scratch: ByteBuffer?): ByteBuffer? {
    src.rewind()
    val needed = target.byteCount
    if (src.remaining() >= needed) {
        target.copyPixelsFromBuffer(src)
        return scratch
    }
    val s = scratch?.takeIf { it.capacity() == needed } ?: ByteBuffer.allocateDirect(needed)
    s.clear(); s.put(src); s.rewind()
    target.copyPixelsFromBuffer(s)
    return s
}
