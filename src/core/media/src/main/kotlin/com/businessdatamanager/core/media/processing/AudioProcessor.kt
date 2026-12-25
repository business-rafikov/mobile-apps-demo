package com.businessdatamanager.core.media.processing

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.data.openChosen
import com.businessdatamanager.core.media.audio.CopyrightTagReader
import com.businessdatamanager.core.media.audio.Mp4TagWriter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Result of processing a recorded or picked clip. */
internal sealed interface AudioResult {
    /** The re-encoded clip in a temp file (the caller deletes it). */
    data class Done(val file: File, val duration: Duration) : AudioResult

    data object TooLong : AudioResult

    data object Unreadable : AudioResult
}

/**
 * The audio processing pipeline (`claude/features/capture.md`, *Audio*) for recorded and picked clips: rejects clips
 * longer than the maximum, re-encodes with the platform codecs (which strips every tag) and writes back only the
 * source's artist and copyright. Off the main thread.
 */
internal class AudioProcessor(
    private val resolver: ContentResolver,
    private val tempFiles: TempFiles,
    private val background: CoroutineDispatcher,
    private val reencoder: AudioReencoder = AudioReencoder()
) {
    /** A clip picked with the system file picker; its temp copy is deleted afterwards. */
    suspend fun processPicked(source: Uri, maxDuration: Duration): AudioResult = withContext(background) {
        val copy = tempFiles.newFile(SOURCE_EXTENSION)
        try {
            val stream = resolver.openChosen(source) ?: return@withContext AudioResult.Unreadable
            stream.use { input -> FileOutputStream(copy).use { input.copyTo(it) } }
            process(copy, maxDuration)
        } finally {
            copy.delete()
        }
    }

    /** A clip recorded in the app; the caller deletes [recording]. */
    suspend fun processRecorded(recording: File, maxDuration: Duration): AudioResult =
        withContext(background) { process(recording, maxDuration) }

    private fun process(source: File, maxDuration: Duration): AudioResult {
        val metadata = metadata(source)
        return when {
            metadata == null -> AudioResult.Unreadable
            metadata.first > maxDuration + TOLERANCE -> AudioResult.TooLong
            else -> reencoded(source, metadata.second, maxDuration)
        }
    }

    private fun reencoded(source: File, artist: String?, maxDuration: Duration): AudioResult {
        val copyright = CopyrightTagReader.read(source)
        val target = tempFiles.newFile(TARGET_EXTENSION)
        return try {
            val duration = reencoder.reencode(source, target, maxDuration + TOLERANCE).microseconds
            Mp4TagWriter.addTags(target, artist, copyright)
            when {
                !duration.isPositive() -> AudioResult.Unreadable.also { target.delete() }
                duration > maxDuration + TOLERANCE -> AudioResult.TooLong.also { target.delete() }
                else -> AudioResult.Done(target, duration.coerceAtMost(maxDuration))
            }
        } catch (e: IOException) {
            target.delete()
            if (e.isStorageFull()) throw e
            AudioResult.Unreadable
        }
    }

    /** Duration and artist of the source, or `null` when the platform cannot read it. */
    private fun metadata(source: File): Pair<Duration, String?>? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(source.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.milliseconds ?: return null
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf {
                it.isNotEmpty()
            }
            duration to artist
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: RuntimeException) {
            // setDataSource reports unreadable files as RuntimeException.
            null
        } finally {
            retriever.release()
        }
    }

    private companion object {
        const val SOURCE_EXTENSION = "audio"
        const val TARGET_EXTENSION = "m4a"

        /** Encoder padding and rounding may add a few milliseconds to a clip at the limit. */
        val TOLERANCE = 500.milliseconds
    }
}
