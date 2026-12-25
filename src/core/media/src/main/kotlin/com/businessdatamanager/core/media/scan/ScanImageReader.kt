package com.businessdatamanager.core.media.scan

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import com.businessdatamanager.core.data.openChosen
import com.businessdatamanager.core.model.field.ScanFormat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads a QR or a linear barcode from an image taken with the system camera (`TakePicture`) or picked with the photo
 * picker (`claude/features/capture.md`, *Scanned codes*). Needs no camera or storage permission. The image is only
 * decoded in memory (downsampled, `claude/main/robustness.md`); it is never stored, and the caller deletes the temp
 * file.
 */
class ScanImageReader(
    private val contentResolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher,
    private val decoder: ScanDecoder = ScanDecoder()
) {
    /** For a `QR` field. */
    suspend fun readQr(uri: Uri): ScanDecodeResult = read(uri, decoder::decodeQr)

    /** For a `BARCODE` field that accepts [formats]. */
    suspend fun readBarcode(uri: Uri, formats: Set<ScanFormat>): ScanDecodeResult =
        read(uri) { pixels, width, height -> decoder.decodeBarcode(pixels, width, height, formats) }

    private suspend fun read(uri: Uri, decode: (IntArray, Int, Int) -> ScanDecodeResult): ScanDecodeResult =
        withContext(ioDispatcher) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openChosen(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
            }
            val bitmap = contentResolver.openChosen(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            if (bitmap == null) {
                ScanDecodeResult.Unreadable
            } else {
                try {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    decode(pixels, bitmap.width, bitmap.height)
                } finally {
                    bitmap.recycle()
                }
            }
        }

    internal companion object {
        /** Long edge used for decoding; large enough for a code filling a fifth of a photo. */
        const val MAX_DECODE_EDGE_PX = 2048

        /** Largest power of two that keeps the long edge at or above [MAX_DECODE_EDGE_PX]. */
        fun sampleSize(width: Int, height: Int): Int {
            var sample = 1
            val longEdge = maxOf(width, height)
            while (longEdge / (sample * 2) >= MAX_DECODE_EDGE_PX) sample *= 2
            return sample
        }
    }
}
