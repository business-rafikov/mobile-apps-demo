package com.businessdatamanager.core.forms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import com.businessdatamanager.core.data.StoredAudioClip
import com.businessdatamanager.core.data.StoredPhoto
import com.businessdatamanager.core.media.AudioSection
import com.businessdatamanager.core.media.AudioState
import com.businessdatamanager.core.media.MediaActions
import com.businessdatamanager.core.media.PhotoSection
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.PhotoPolicy

/** The photos and clips of a form's record, and what the media controls show. */
data class FormMediaState(
    val photos: List<StoredPhoto> = emptyList(),
    val clips: List<StoredAudioClip> = emptyList(),
    val photoPolicy: PhotoPolicy = PhotoPolicy.NONE,
    val audioPolicy: AudioPolicy? = null,
    val audio: AudioState = AudioState(),
    val busy: Boolean = false
)

/** What the media sections of a form show and call. */
class FormMedia(val state: FormMediaState, val actions: MediaActions, val thumbnail: suspend (String) -> ImageBitmap?)

@Composable
fun FormAttachments.mediaState(): FormMediaState {
    val photos by photos.collectAsState()
    val clips by clips.collectAsState()
    val audio by audio.state.collectAsState()
    val busy by jobs.processing.collectAsState()
    return FormMediaState(photos, clips, limits.photos, limits.audio, audio, busy)
}

/** The photo section; disabled while a clip is recorded. */
@Composable
fun FormPhotos(label: String, media: FormMedia, enabled: Boolean, showMinimumError: Boolean = false) = PhotoSection(
    label = label,
    photos = media.state.photos,
    policy = media.state.photoPolicy,
    thumbnail = media.thumbnail,
    busy = media.state.busy,
    enabled = enabled && !media.state.audio.recording,
    showMinimumError = showMinimumError,
    actions = media.actions
)

/** The audio section; nothing for records without clips. */
@Composable
fun FormClips(label: String, media: FormMedia, enabled: Boolean, showMinimumError: Boolean = false) {
    AudioSection(
        label = label,
        clips = media.state.clips,
        policy = media.state.audioPolicy ?: return,
        state = media.state.audio,
        busy = media.state.busy,
        enabled = enabled,
        showMinimumError = showMinimumError,
        actions = media.actions
    )
}
