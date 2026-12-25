package com.businessdatamanager.core.media.processing

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.io.IOException
import kotlin.time.Duration

/**
 * In-app recording with `MediaRecorder` (`claude/features/capture.md`, *Audio*): AAC-LC, mono, 64 kbps in MPEG-4, into
 * a temp file. The recording stops by itself at the maximum clip duration. Needs `RECORD_AUDIO`, which the screen
 * requests when the user taps Record.
 */
internal class AudioRecorder(private val context: Context, private val tempFiles: TempFiles) {
    private var recorder: MediaRecorder? = null
    private var output: File? = null

    /**
     * @param onLimitReached called (on the main thread) when [maxDuration] is reached; the caller then calls [stop]
     * @throws IOException when recording cannot start (microphone busy, storage problem)
     */
    fun start(maxDuration: Duration, onLimitReached: () -> Unit) {
        check(recorder == null) { "already recording" }
        val file = tempFiles.newFile(EXTENSION)
        val media = newRecorder()
        try {
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioChannels(1)
            media.setAudioEncodingBitRate(BIT_RATE)
            media.setAudioSamplingRate(SAMPLE_RATE)
            media.setMaxDuration(maxDuration.inWholeMilliseconds.toInt())
            media.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimitReached()
            }
            media.setOutputFile(file.absolutePath)
            media.prepare()
            media.start()
        } catch (expected: RuntimeException) {
            // Its native side reports a busy or refused microphone with this general type.
            media.release()
            file.delete()
            throw IOException("recording failed", expected)
        } catch (e: IOException) {
            media.release()
            file.delete()
            throw e
        }
        recorder = media
        output = file
    }

    /** Stops and returns the clip recorded so far; `null` when nothing usable was recorded. */
    fun stop(): File? {
        val media = recorder ?: return null
        val file = output
        recorder = null
        output = null
        val stopped = try {
            media.stop()
            true
        } catch (_: RuntimeException) {
            // MediaRecorder throws when stopped right after starting, before any audio was written.
            false
        } finally {
            media.release()
        }
        return file.takeIf { stopped && it != null && it.length() > 0 } ?: run {
            file?.delete()
            null
        }
    }

    @Suppress("DEPRECATION") // The Context constructor exists only from Android 12; minSdk is 26.
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

    private companion object {
        const val EXTENSION = "m4a"
        const val BIT_RATE = 64_000
        const val SAMPLE_RATE = 44_100
    }
}
