package com.businessdatamanager.core.media

import android.graphics.Bitmap
import android.net.Uri
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import java.io.File

/**
 * Adds, orders and removes the photos and clips of the record being captured (`claude/features/capture.md`). Every
 * action runs through [jobs], one at a time.
 *
 * @param prepare marks the form as changed and writes its draft now, returning the record ID; the draft protects new
 *   photos and clips from the orphan sweep
 */
class AttachmentEditor(
    private val jobs: MediaJobs,
    private val attachments: RecordAttachments,
    private val prepare: suspend () -> String,
    private val diagnostics: Diagnostics,
    private val onEvent: (MediaEvent) -> Unit
) {
    fun addPhotos(sources: List<Uri>, cleanup: () -> Unit = {}) = jobs.run(cleanup) {
        for (source in sources) if (!photoAdded(attachments.addPhoto(prepare(), source))) break
    }

    /** Runs [action], such as opening the camera, when there is space for what it adds; otherwise only says so. */
    fun withSpace(action: () -> Unit) = jobs.run {
        if (attachments.hasSpace()) action() else onEvent(MediaEvent.SPACE_LOW)
    }

    fun addClips(sources: List<Uri>) = jobs.run {
        for (source in sources) if (!clipAdded(attachments.addPickedClip(prepare(), source))) break
    }

    fun addRecording(recording: File) = jobs.run(cleanup = { recording.delete() }) {
        clipAdded(attachments.addRecording(prepare(), recording))
    }

    /** Moves [id] by [offset] places in [current], which is the record's order of that kind. */
    fun move(kind: AttachmentKind, recordId: String, current: List<String>, id: String, offset: Int) {
        val from = current.indexOf(id)
        val to = from + offset
        if (from < 0 || to !in current.indices) return
        val order = current.toMutableList().apply { add(to, removeAt(from)) }
        jobs.run { attachments.reorder(kind, recordId, order) }
    }

    fun remove(kind: AttachmentKind, id: String) = jobs.run { attachments.delete(kind, id) }

    /** A small copy of a stored photo for the list (decrypted in memory only); `null` = it cannot be read. */
    suspend fun thumbnail(photoId: String): Bitmap? {
        var image: Bitmap? = null
        diagnostics.attempt(ERROR_THUMBNAIL, CONTEXT) { image = attachments.thumbnail(photoId, THUMBNAIL_EDGE_PX) }
        return image
    }

    /** `false` when adding should stop (limit reached or storage full). */
    private fun photoAdded(outcome: AttachmentOutcome): Boolean = when (outcome) {
        AttachmentOutcome.ADDED -> true
        AttachmentOutcome.LIMIT_REACHED -> false.also { onEvent(MediaEvent.PHOTO_LIMIT) }
        AttachmentOutcome.STORAGE_FULL -> false.also { onEvent(MediaEvent.STORAGE_FULL) }
        AttachmentOutcome.SPACE_LOW -> false.also { onEvent(MediaEvent.SPACE_LOW) }
        else -> true.also { onEvent(MediaEvent.PHOTO_UNREADABLE) }
    }

    private fun clipAdded(outcome: AttachmentOutcome): Boolean = when (outcome) {
        AttachmentOutcome.ADDED -> true
        AttachmentOutcome.LIMIT_REACHED -> false.also { onEvent(MediaEvent.CLIP_LIMIT) }
        AttachmentOutcome.STORAGE_FULL -> false.also { onEvent(MediaEvent.STORAGE_FULL) }
        AttachmentOutcome.SPACE_LOW -> false.also { onEvent(MediaEvent.SPACE_LOW) }
        AttachmentOutcome.TOO_LONG -> true.also { onEvent(MediaEvent.CLIP_TOO_LONG) }
        AttachmentOutcome.UNREADABLE -> true.also { onEvent(MediaEvent.CLIP_UNREADABLE) }
    }

    private companion object {
        const val ERROR_THUMBNAIL = "media.thumbnail_failed"
        const val CONTEXT = "media"
        const val THUMBNAIL_EDGE_PX = 256
    }
}
