package com.businessdatamanager.core.media.processing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.businessdatamanager.core.media.audio.CopyrightTagReader
import com.businessdatamanager.core.media.audio.Mp4TagWriter
import com.businessdatamanager.core.model.domain.PhotoPolicy
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The photo and audio pipelines with the device's real platform codecs (claude/features/capture.md), on generated
 * images and sounds only. Runs only when instrumented tests are requested (claude/dev/testing.md).
 */
@RunWith(AndroidJUnit4::class)
class MediaPipelineTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val temp = TempFiles(context)
    private val created = mutableListOf<File>()

    @After
    fun tearDown() = created.forEach { it.delete() }

    @Test
    fun photosAreTurnedResizedAndStrippedOfExif() = runBlocking {
        val source = temp.newFile("jpg").also(created::add)
        FileOutputStream(source).use {
            Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
                .compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        ExifInterface(source.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "52/1,31/1,0/1")
            setAttribute(ExifInterface.TAG_MAKE, "Sample")
            saveAttributes()
        }

        val result = PhotoProcessor(context.contentResolver, temp, Dispatchers.Default)
            .process(Uri.fromFile(source), PhotoPolicy(maxCount = 1))
        val processed = requireNotNull(result).also(created::add)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(processed.absolutePath, bounds)
        assertEquals(1500, bounds.outWidth)
        assertEquals(2000, bounds.outHeight)
        val exif = ExifInterface(processed.absolutePath)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
    }

    @Test
    fun audioIsReencodedToMonoAacWithItsCopyrightKept() {
        val source = temp.newFile("wav").also(created::add).apply { writeBytes(stereoWav(seconds = 2, rate = 48_000)) }
        val target = temp.newFile("m4a").also(created::add)

        val durationUs = AudioReencoder().reencode(source, target, limit = 5.seconds)
        Mp4TagWriter.addTags(target, artist = "Someone", copyright = "Sample Label")

        assertTrue("duration $durationUs", abs(durationUs - 2_000_000) < 200_000)
        val extractor = MediaExtractor().apply { setDataSource(target.absolutePath) }
        val format = extractor.getTrackFormat(0)
        extractor.release()
        assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, format.getString(MediaFormat.KEY_MIME))
        assertEquals(1, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        assertEquals("Sample Label", CopyrightTagReader.read(target))
    }

    @Test
    fun pickedClipsLongerThanTheMaximumAreRejected() = runBlocking {
        val source = temp.newFile("wav").also(created::add).apply { writeBytes(stereoWav(seconds = 3, rate = 44_100)) }

        val result = AudioProcessor(context.contentResolver, temp, Dispatchers.Default)
            .processPicked(Uri.fromFile(source), maxDuration = 1.seconds)

        assertEquals(AudioResult.TooLong, result)
    }

    /** A generated 440 Hz tone as 16-bit stereo PCM WAV. */
    private fun stereoWav(seconds: Int, rate: Int): ByteArray {
        val frames = seconds * rate
        val data = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames) { i ->
            val sample = (sin(2 * PI * 440 * i / rate) * 8000).toInt().toShort()
            data.putShort(sample).putShort(sample)
        }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt(36 + data.capacity()).put("WAVE".toByteArray())
            put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4)
                .putShort(4).putShort(16)
            put("data".toByteArray()).putInt(data.capacity())
        }
        return header.array() + data.array()
    }
}
