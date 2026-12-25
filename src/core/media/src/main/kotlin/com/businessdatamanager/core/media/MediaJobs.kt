package com.businessdatamanager.core.media

import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Messages about photos, clips and code reading, each shown once as a short message. */
enum class MediaEvent {
    PHOTO_LIMIT,
    PHOTO_UNREADABLE,
    CLIP_LIMIT,
    CLIP_TOO_LONG,
    CLIP_UNREADABLE,
    STORAGE_FULL,

    /** Fewer than [ATTACHMENT_SPACE_BYTES] are free, so nothing was started. */
    SPACE_LOW,

    /** Something else could not be stored, moved or deleted. */
    SAVE_FAILED,
    RECORDING_FAILED,
    PLAYBACK_FAILED,
    CODE_NOT_FOUND,
    CODE_SEVERAL,
    CODE_UNREADABLE,

    /** The device has no camera app or no app to choose files. */
    NO_APP
}

/**
 * Runs the media actions of the Capture tab one at a time (`claude/features/progress-feedback.md`,
 * *Double-activation guard*): while one runs ([processing]), the media controls are disabled and show the busy
 * indicator, and a second start is ignored. An action whose data or files fail ends with a message.
 */
class MediaJobs(
    private val scope: CoroutineScope,
    private val diagnostics: Diagnostics,
    private val onEvent: (MediaEvent) -> Unit
) {
    private val mutableProcessing = MutableStateFlow(false)
    val processing: StateFlow<Boolean> = mutableProcessing.asStateFlow()

    /** Starts [action]; [cleanup] runs afterwards, and at once when the action is ignored. */
    fun run(cleanup: () -> Unit = {}, action: suspend () -> Unit) {
        if (!mutableProcessing.compareAndSet(expect = false, update = true)) {
            cleanup()
            return
        }
        scope.launch {
            try {
                diagnostics.attempt(ERROR_FAILED, CONTEXT, action)?.let {
                    onEvent(if (it.isStorageFull()) MediaEvent.STORAGE_FULL else MediaEvent.SAVE_FAILED)
                }
            } finally {
                cleanup()
                mutableProcessing.value = false
            }
        }
    }

    private companion object {
        const val ERROR_FAILED = "media.action_failed"
        const val CONTEXT = "media"
    }
}
