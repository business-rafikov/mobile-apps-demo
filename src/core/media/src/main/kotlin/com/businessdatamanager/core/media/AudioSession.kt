package com.businessdatamanager.core.media

import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.model.domain.AudioPolicy
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * @property recording a recording is running; the screen shows the indicator and [elapsedSeconds]
 * @property playingClipId the clip being played, if any
 */
data class AudioState(val recording: Boolean = false, val elapsedSeconds: Long = 0, val playingClipId: String? = null)

/**
 * Recording and playback on the Capture tab (`claude/features/capture.md`, *Audio*). Recording stops at the maximum
 * clip duration and when the screen is left; the clip recorded so far is kept. One clip plays at a time.
 */
class AudioSession(
    private val scope: CoroutineScope,
    private val devices: AudioDevices,
    private val attachments: RecordAttachments,
    private val policy: AudioPolicy?,
    private val diagnostics: Diagnostics,
    private val onRecorded: (File) -> Unit,
    private val onEvent: (MediaEvent) -> Unit
) {
    private val mutableState = MutableStateFlow(AudioState())
    private var ticker: Job? = null
    private var starting: Job? = null
    private var opening: Job? = null
    val state: StateFlow<AudioState> = mutableState.asStateFlow()

    /** Starts recording; the screen has already made sure the microphone permission is granted. */
    fun startRecording() {
        val limits = policy ?: return
        if (mutableState.value.recording || starting?.isActive == true) return
        stopPlayback()
        starting = scope.launch {
            if (attachments.hasSpace()) begin(limits) else onEvent(MediaEvent.SPACE_LOW)
        }
    }

    private fun begin(limits: AudioPolicy) {
        try {
            devices.startRecording(limits.maxClipDuration) { scope.launch { stopRecording() } }
            mutableState.value = mutableState.value.copy(recording = true, elapsedSeconds = 0)
            ticker = scope.launch {
                while (true) {
                    delay(SECOND_MS)
                    mutableState.value = mutableState.value.copy(elapsedSeconds = mutableState.value.elapsedSeconds + 1)
                }
            }
        } catch (_: IOException) {
            onEvent(MediaEvent.RECORDING_FAILED)
        }
    }

    /** Stops recording (by the user, at the limit, or because the screen was left) and adds the clip. */
    fun stopRecording() {
        if (!mutableState.value.recording) return
        ticker?.cancel()
        ticker = null
        mutableState.value = mutableState.value.copy(recording = false)
        devices.stopRecording()?.let(onRecorded)
    }

    fun play(clipId: String) {
        stopPlayback()
        opening = scope.launch {
            diagnostics.attempt(ERROR_PLAYBACK, CONTEXT) {
                val clip = attachments.openClip(clipId)
                // Stopped while it was opened, e.g., because the screen was left.
                if (!isActive) return@attempt clip.close()
                devices.play(clip) {
                    mutableState.value = mutableState.value.copy(playingClipId = null)
                }
                mutableState.value = mutableState.value.copy(playingClipId = clipId)
            }?.let { onEvent(MediaEvent.PLAYBACK_FAILED) }
        }
    }

    fun stopPlayback() {
        opening?.cancel()
        devices.stopPlayback()
        mutableState.value = mutableState.value.copy(playingClipId = null)
    }

    /** When the screen goes away: keeps the recording made so far, stops playback. */
    fun release() {
        starting?.cancel()
        stopRecording()
        stopPlayback()
    }

    private companion object {
        const val ERROR_PLAYBACK = "media.playback_failed"
        const val CONTEXT = "media"
        const val SECOND_MS = 1_000L
    }
}
