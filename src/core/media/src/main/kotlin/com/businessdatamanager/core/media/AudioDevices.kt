package com.businessdatamanager.core.media

import android.content.Context
import com.businessdatamanager.core.media.processing.AudioRecorder
import com.businessdatamanager.core.media.processing.ClipPlayer
import com.businessdatamanager.core.media.processing.TempFiles
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.channels.SeekableByteChannel
import javax.inject.Inject
import kotlin.time.Duration

/** The microphone and the speaker, as the Capture tab uses them (`claude/features/capture.md`, *Audio*). */
interface AudioDevices {
    /** @throws java.io.IOException when recording cannot start */
    fun startRecording(maxDuration: Duration, onLimitReached: () -> Unit)

    /** The clip recorded so far, or `null` when nothing usable was recorded. */
    fun stopRecording(): File?

    /** @throws java.io.IOException when the clip cannot be played */
    fun play(channel: SeekableByteChannel, onEnd: () -> Unit)

    fun stopPlayback()
}

internal class PlatformAudioDevices @Inject constructor(@ApplicationContext context: Context) : AudioDevices {
    private val recorder = AudioRecorder(context, TempFiles(context))
    private val player = ClipPlayer()

    override fun startRecording(maxDuration: Duration, onLimitReached: () -> Unit) =
        recorder.start(maxDuration, onLimitReached)

    override fun stopRecording(): File? = recorder.stop()

    override fun play(channel: SeekableByteChannel, onEnd: () -> Unit) = player.play(channel, onEnd)

    override fun stopPlayback() = player.stop()
}

@Module
@InstallIn(ViewModelComponent::class)
internal interface AudioDevicesModule {
    @Binds
    fun bindAudioDevices(devices: PlatformAudioDevices): AudioDevices
}
