package com.businessdatamanager.core.media.processing

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.businessdatamanager.core.data.openChosen
import com.businessdatamanager.core.model.domain.PhotoPolicy
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The photo processing pipeline (`claude/features/capture.md`, *Photos*): decodes a downsampled copy, applies the EXIF
 * orientation to the pixels, resizes to the policy's long edge and re-encodes it as JPEG with the platform encoder.
 * Re-encoding drops every EXIF field (location, device, time, thumbnail); the original file is never copied.
 */
internal class PhotoProcessor(
    private val resolver: ContentResolver,
    private val tempFiles: TempFiles,
    private val background: CoroutineDispatcher
) {
    /**
     * @return the processed JPEG in a temp file (the caller deletes it), or `null` when the picture cannot be decoded
     * @throws IOException when the result cannot be written (e.g., the storage is full)
     */
    suspend fun process(source: Uri, policy: PhotoPolicy): File? = withContext(background) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openChosen(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        val orientation =
            resolver.openChosen(source)?.use { exifOrientation(it) } ?: ExifInterface.ORIENTATION_NORMAL
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, policy.maxLongEdgePx)
        }
        val decoded = resolver.openChosen(source)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return@withContext null
        val result = transformed(decoded, orientation, policy.maxLongEdgePx)
        try {
            val target = tempFiles.newFile(JPEG_EXTENSION)
            try {
                FileOutputStream(target).use { out ->
                    encodeTo(out) { result.compress(Bitmap.CompressFormat.JPEG, policy.quality, it) }
                }
                target
            } catch (e: IOException) {
                target.delete()
                throw e
            }
        } finally {
            if (result !== decoded) result.recycle()
            decoded.recycle()
        }
    }

    private fun exifOrientation(input: java.io.InputStream): Int = try {
        ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /** Scales to [maxLongEdge] and turns the pixels as the EXIF orientation says. */
    private fun transformed(bitmap: Bitmap, orientation: Int, maxLongEdge: Int): Bitmap {
        val matrix = Matrix()
        val longEdge = maxOf(bitmap.width, bitmap.height)
        if (longEdge > maxLongEdge) {
            val scale = maxLongEdge.toFloat() / longEdge
            matrix.postScale(scale, scale)
        }
        orient(matrix, orientation)
        return if (matrix.isIdentity) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }

    private fun orient(matrix: Matrix, orientation: Int) {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(HALF_TURN)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(QUARTER_TURN)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(QUARTER_TURN)

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(-QUARTER_TURN)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(-QUARTER_TURN)

            else -> Unit
        }
    }

    internal companion object {
        /**
         * The platform encoder hides the error of the stream it writes to and only returns `false`; this throws the
         * error, so that a full storage is recognized.
         */
        fun encodeTo(out: OutputStream, encode: (OutputStream) -> Boolean) {
            val remembering = RememberingStream(out)
            val isEncoded = encode(remembering)
            remembering.error?.let { throw it }
            if (!isEncoded) throw IOException("encoding failed")
        }

        private const val JPEG_EXTENSION = "jpg"
        private const val QUARTER_TURN = 90f
        private const val HALF_TURN = 180f

        /** Largest power of two that keeps the long edge at or above [maxLongEdge], so memory stays bounded. */
        fun sampleSize(width: Int, height: Int, maxLongEdge: Int): Int {
            var sample = 1
            val longEdge = maxOf(width, height)
            while (longEdge / (sample * 2) >= maxLongEdge) sample *= 2
            return sample
        }
    }
}

private class RememberingStream(private val out: OutputStream) : OutputStream() {
    var error: IOException? = null
        private set

    override fun write(b: Int) = remembering { out.write(b) }

    override fun write(b: ByteArray, off: Int, len: Int) = remembering { out.write(b, off, len) }

    override fun flush() = remembering { out.flush() }

    private inline fun remembering(write: () -> Unit) = try {
        write()
    } catch (e: IOException) {
        if (error == null) error = e
        throw e
    }
}
