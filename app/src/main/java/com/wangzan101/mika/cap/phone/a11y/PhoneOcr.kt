package com.wangzan101.mika.cap.phone.a11y

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.wangzan101.mika.core.screen.uistate.VisibleTextLine
import com.wangzan101.mika.core.screen.uistate.normalize
import com.wangzan101.mika.diag.MikaLog
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device Latin OCR (ML Kit), used by Direct Control screen reading when the
 * accessibility tree is sparse. Runs locally; no model download.
 */
internal object PhoneOcr {
    private const val TAG = "PhoneOcr"

    private val latin: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun read(bitmap: Bitmap): List<VisibleTextLine> {
        val image = try { InputImage.fromBitmap(bitmap, 0) } catch (e: Exception) {
            bitmap.recycle()
            throw e
        }
        return suspendCancellableCoroutine { continuation ->
            try {
                latin.process(image).addOnCompleteListener { done ->
                    val lines = mutableListOf<VisibleTextLine>()
                    if (done.isSuccessful) {
                        done.result?.textBlocks?.forEach { block -> block.lines.forEach { line ->
                            val box = line.boundingBox ?: return@forEach
                            val value = line.text.trim()
                            if (value.isNotEmpty()) lines += VisibleTextLine(value, listOf(
                                normalize(box.left, bitmap.width), normalize(box.top, bitmap.height),
                                normalize(box.right, bitmap.width), normalize(box.bottom, bitmap.height),
                            ), line.confidence.takeIf { it > 0f })
                        } }
                    } else {
                        MikaLog.w(TAG, "recognizer failed", done.exception)
                    }
                    bitmap.recycle()
                    if (continuation.isActive) {
                        if (done.isSuccessful) continuation.resume(lines)
                        else continuation.resumeWithException(IllegalStateException("text recognition failed"))
                    }
                }
            } catch (e: Exception) {
                bitmap.recycle()
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }
    }
}
