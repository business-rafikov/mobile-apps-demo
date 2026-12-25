package com.businessdatamanager.core.forms

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.data.StoredAudioClip
import com.businessdatamanager.core.data.StoredPhoto
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.media.AttachmentEditor
import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.media.AttachmentLimits
import com.businessdatamanager.core.media.AudioDevices
import com.businessdatamanager.core.media.AudioSession
import com.businessdatamanager.core.media.MediaEvent
import com.businessdatamanager.core.media.MediaJobs
import com.businessdatamanager.core.media.PictureActions
import com.businessdatamanager.core.media.PictureInput
import com.businessdatamanager.core.media.RecordAttachments
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.ui.form.FieldInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

/** The record a form edits: its ID, and the waiting photo and clip changes of an existing one (`null` = new). */
data class AttachmentOwner(val recordId: String, val staging: MediaStaging?)

/** What the attachments of a form call back. */
class AttachmentCallbacks(
    /** Marks the form as changed and writes its draft now; the draft protects new photos and clips. */
    val prepare: suspend () -> Unit,
    /** Keeps the changed staging of an existing record. */
    val stage: (MediaStaging) -> Unit,
    /** A code was read into a `QR` or `BARCODE` field. */
    val onScanRead: (FieldId, FieldInput) -> Unit = { _, _ -> }
)

/**
 * The photos and clips of a form (`claude/features/capture.md`, *Item form*): adding, recording and playing them, and
 * moving and removing them, which waits for Save in the [MediaStaging] of an existing record.
 *
 * @param owner the edited record whenever it or its staging changes
 * @param current the edited record now
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FormAttachments(
    scope: CoroutineScope,
    stored: RecordAttachments,
    val limits: AttachmentLimits,
    pictureInput: PictureInput,
    devices: AudioDevices,
    saved: SavedStateHandle,
    owner: Flow<AttachmentOwner>,
    private val current: () -> AttachmentOwner,
    private val callbacks: AttachmentCallbacks,
    private val diagnostics: Diagnostics
) {
    private val eventChannel = Channel<MediaEvent>(Channel.BUFFERED)
    val events: Flow<MediaEvent> = eventChannel.receiveAsFlow()

    /** The photos the form shows: for an existing record without the removed ones, in the arranged order. */
    val photos: StateFlow<List<StoredPhoto>> = owner.map { it.recordId }.distinctUntilChanged()
        .flatMapLatest { stored.photos(it) }
        .combine(owner.map { it.staging }.distinctUntilChanged()) { list, staging ->
            staging?.shown(list, staging.photoOrder) { it.id } ?: list
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val clips: StateFlow<List<StoredAudioClip>> = owner.map { it.recordId }.distinctUntilChanged()
        .flatMapLatest { stored.clips(it) }
        .combine(owner.map { it.staging }.distinctUntilChanged()) { list, staging ->
            staging?.shown(list, staging.clipOrder) { it.id } ?: list
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Runs the media actions one at a time; their controls show its busy state. */
    val jobs = MediaJobs(scope, diagnostics, ::onEvent)

    val editor = AttachmentEditor(
        jobs = jobs,
        attachments = stored,
        prepare = {
            callbacks.prepare()
            current().recordId
        },
        diagnostics = diagnostics,
        onEvent = ::onEvent
    )

    val pictures = PictureActions(
        jobs = jobs,
        input = pictureInput,
        editor = editor,
        saved = saved,
        onScanRead = callbacks.onScanRead,
        onEvent = ::onEvent
    )

    val audio = AudioSession(
        scope = scope,
        devices = devices,
        attachments = stored,
        policy = limits.audio,
        diagnostics = diagnostics,
        onRecorded = { editor.addRecording(it) },
        onEvent = ::onEvent
    )

    /** The record has at least the photos and clips it needs. */
    val hasEnough: Boolean
        get() = photos.value.size >= limits.photos.minCount && clips.value.size >= (limits.audio?.minCount ?: 0)

    fun addPhotos(sources: List<Uri>) = editor.addPhotos(sources)

    fun move(kind: AttachmentKind, id: String, offset: Int) {
        val (recordId, staging) = current()
        val shown = shown(kind)
        if (staging == null) return editor.move(kind, recordId, shown, id, offset)
        val from = shown.indexOf(id)
        val to = from + offset
        if (from < 0 || to !in shown.indices || jobs.processing.value) return
        val order = shown.toMutableList().apply { add(to, removeAt(from)) }
        callbacks.stage(
            if (kind == AttachmentKind.PHOTO) staging.copy(photoOrder = order) else staging.copy(clipOrder = order)
        )
    }

    fun remove(kind: AttachmentKind, id: String) {
        val staging = current().staging
        if (staging == null || id !in staging.original) return editor.remove(kind, id)
        if (!jobs.processing.value) callbacks.stage(staging.copy(removed = staging.removed + id))
    }

    private fun shown(kind: AttachmentKind): List<String> =
        if (kind == AttachmentKind.PHOTO) photos.value.map { it.id } else clips.value.map { it.id }

    private fun onEvent(event: MediaEvent) {
        if (event == MediaEvent.STORAGE_FULL || event == MediaEvent.SPACE_LOW) diagnostics.event(EVENT_NO_SPACE)
        eventChannel.trySend(event)
    }

    /** Opens another app with [launch], or tells that this device has none for it. */
    internal fun openApp(onMissing: () -> Unit = {}, launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            missing(onMissing)
        } catch (_: SecurityException) {
            // The only app for it does not let others open it.
            missing(onMissing)
        }
    }

    private fun missing(onMissing: () -> Unit) {
        onMissing()
        eventChannel.trySend(MediaEvent.NO_APP)
    }

    private companion object {
        const val EVENT_NO_SPACE = "attachments.no_space"
    }
}
