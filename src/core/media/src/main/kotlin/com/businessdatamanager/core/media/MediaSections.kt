package com.businessdatamanager.core.media

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.StoredAudioClip
import com.businessdatamanager.core.data.StoredPhoto
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.ui.component.BusyCircle
import com.businessdatamanager.core.ui.component.rememberBusyIndicatorVisible
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.locale.formattingLocale
import java.util.Locale
import kotlin.time.Duration
import kotlinx.coroutines.delay

/**
 * The photos of the record (`claude/features/capture.md`, *Photos*): count and limit, each photo with Earlier, Later
 * and Remove, and Take photo / Choose photos while the maximum is not reached.
 */
@Composable
fun PhotoSection(
    label: String,
    photos: List<StoredPhoto>,
    policy: PhotoPolicy,
    thumbnail: suspend (String) -> ImageBitmap?,
    busy: Boolean,
    enabled: Boolean,
    showMinimumError: Boolean,
    actions: MediaActions
) {
    val error = if (showMinimumError && photos.size < policy.minCount) {
        pluralStringResource(R.plurals.capture_photos_minimum, policy.minCount, policy.minCount)
    } else {
        null
    }
    LabeledGroup(label, error) {
        Text(pluralStringResource(R.plurals.capture_photos_count, policy.maxCount, photos.size, policy.maxCount))
        photos.forEachIndexed { index, photo ->
            AttachmentRow(
                position = index,
                count = photos.size,
                enabled = enabled,
                onMove = { offset -> actions.movePhoto(photo.id, offset) },
                onRemove = { actions.removePhoto(photo.id) },
                leading = { Thumbnail(photo.id, index, thumbnail) }
            )
        }
        if (photos.size < policy.maxCount) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.takePhoto, enabled = enabled) {
                    Text(stringResource(R.string.capture_photo_take))
                }
                OutlinedButton(onClick = actions.pickPhotos, enabled = enabled) {
                    Text(stringResource(R.string.capture_photo_choose))
                }
            }
        }
        ProcessingNote(busy)
    }
}

/**
 * The audio clips of the record (`claude/features/capture.md`, *Audio*): count, limit and maximum duration, the
 * recording indicator with the elapsed time, each clip with Play, Earlier, Later and Remove, and Record / Choose audio
 * files while the maximum is not reached.
 */
@Composable
fun AudioSection(
    label: String,
    clips: List<StoredAudioClip>,
    policy: AudioPolicy,
    state: AudioState,
    busy: Boolean,
    enabled: Boolean,
    showMinimumError: Boolean,
    actions: MediaActions
) {
    val locale = formattingLocale()
    val error = if (showMinimumError && clips.size < policy.minCount) {
        pluralStringResource(R.plurals.capture_audio_minimum, policy.minCount, policy.minCount)
    } else {
        null
    }
    LabeledGroup(label, error) {
        Text(pluralStringResource(R.plurals.capture_audio_count, policy.maxCount, clips.size, policy.maxCount))
        Text(
            stringResource(R.string.capture_audio_max_duration, duration(policy.maxClipDuration, locale)),
            style = MaterialTheme.typography.bodySmall
        )
        clips.forEachIndexed { index, clip ->
            AttachmentRow(
                position = index,
                count = clips.size,
                enabled = enabled && !state.recording,
                onMove = { offset -> actions.moveClip(clip.id, offset) },
                onRemove = { actions.removeClip(clip.id) },
                leading = {
                    ClipLabel(
                        index,
                        clip.duration,
                        state.playingClipId == clip.id,
                        enabled && !state.recording,
                        actions,
                        clip.id
                    )
                }
            )
        }
        if (state.recording) {
            RecordingIndicator(state.elapsedSeconds, onStop = actions.stopRecording)
        } else if (clips.size < policy.maxCount) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.record, enabled = enabled) {
                    Text(stringResource(R.string.capture_audio_record))
                }
                OutlinedButton(onClick = actions.pickClips, enabled = enabled) {
                    Text(stringResource(R.string.capture_audio_choose))
                }
            }
        }
        ProcessingNote(busy)
    }
}

@Composable
private fun AttachmentRow(
    position: Int,
    count: Int,
    enabled: Boolean,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    leading: @Composable () -> Unit
) {
    Column {
        leading()
        FlowRow {
            TextButton(onClick = { onMove(-1) }, enabled = enabled && position > 0) {
                Text(stringResource(R.string.capture_attachment_earlier))
            }
            TextButton(onClick = { onMove(1) }, enabled = enabled && position < count - 1) {
                Text(stringResource(R.string.capture_attachment_later))
            }
            TextButton(onClick = onRemove, enabled = enabled) {
                Text(stringResource(R.string.capture_attachment_remove))
            }
        }
    }
}

@Composable
private fun Thumbnail(photoId: String, index: Int, load: suspend (String) -> ImageBitmap?) {
    val image by produceState<ImageBitmap?>(null, photoId) { value = load(photoId) }
    val description = stringResource(R.string.capture_photo_description, index + 1)
    Surface(
        modifier = Modifier.size(THUMBNAIL).semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun ClipLabel(
    index: Int,
    length: Duration,
    playing: Boolean,
    enabled: Boolean,
    actions: MediaActions,
    clipId: String
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.capture_audio_clip, index + 1, DateUtils.formatElapsedTime(length.inWholeSeconds)))
        OutlinedButton(onClick = { if (playing) actions.stopPlayback() else actions.play(clipId) }, enabled = enabled) {
            Text(stringResource(if (playing) R.string.capture_audio_stop_playback else R.string.capture_audio_play))
        }
    }
}

@Composable
private fun RecordingIndicator(elapsedSeconds: Long, onStop: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier.size(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.size(12.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.error
            ) {
            }
        }
        Text(stringResource(R.string.capture_audio_recording, DateUtils.formatElapsedTime(elapsedSeconds)))
        OutlinedButton(onClick = onStop) { Text(stringResource(R.string.capture_audio_stop_recording)) }
    }
}

/** The busy indicator of a running photo or clip action, after the usual delay. */
@Composable
private fun ProcessingNote(busy: Boolean) {
    if (rememberBusyIndicatorVisible(busy)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BusyCircle(size = 20.dp)
            Text(stringResource(R.string.capture_media_processing), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** "2 minutes", "90 seconds", in the formatting locale. */
private fun duration(value: Duration, locale: Locale): String {
    val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE)
    val minutes = value.inWholeSeconds / SECONDS_PER_MINUTE
    val seconds = value.inWholeSeconds % SECONDS_PER_MINUTE
    return when {
        seconds == 0L -> format.format(Measure(minutes, MeasureUnit.MINUTE))
        minutes == 0L -> format.format(Measure(seconds, MeasureUnit.SECOND))
        else -> format.formatMeasures(Measure(minutes, MeasureUnit.MINUTE), Measure(seconds, MeasureUnit.SECOND))
    }
}

private val THUMBNAIL = 96.dp
private const val SECOND_MS = 1_000L
private const val SECONDS_PER_MINUTE = 60
