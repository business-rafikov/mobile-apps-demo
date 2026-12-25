package com.businessdatamanager.core.testing

import com.businessdatamanager.core.media.AudioDevices
import java.io.File
import java.nio.channels.SeekableByteChannel

/** Records and plays nothing. */
class FakeAudioDevices : AudioDevices {
    var recording = false

    override fun startRecording(maxDuration: kotlin.time.Duration, onLimitReached: () -> Unit) {
        recording = true
    }

    override fun stopRecording(): File? {
        recording = false
        return null
    }

    override fun play(channel: SeekableByteChannel, onEnd: () -> Unit) = Unit

    override fun stopPlayback() = Unit
}
