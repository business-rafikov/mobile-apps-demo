package com.businessdatamanager.core.forms

import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.media.RecordAttachments
import kotlinx.coroutines.flow.first

/** The IDs of the stored photos and clips of [recordId]. */
suspend fun RecordAttachments.storedIds(recordId: String): Set<String> =
    (photos(recordId).first().map { it.id } + clips(recordId).first().map { it.id }).toSet()

/**
 * Carries out the waiting changes of an existing record once it is saved (`claude/features/capture.md`, *Item form*):
 * deletes the removed photos and clips and stores the arranged order. @return the staging after the save
 */
suspend fun RecordAttachments.apply(recordId: String, staging: MediaStaging): MediaStaging {
    val storedPhotos = photos(recordId).first()
    val storedClips = clips(recordId).first()
    storedPhotos.filter { it.id in staging.removed }.forEach { delete(AttachmentKind.PHOTO, it.id) }
    storedClips.filter { it.id in staging.removed }.forEach { delete(AttachmentKind.CLIP, it.id) }
    val photoOrder = staging.shown(storedPhotos, staging.photoOrder) { it.id }.map { it.id }
    val clipOrder = staging.shown(storedClips, staging.clipOrder) { it.id }.map { it.id }
    if (photoOrder.isNotEmpty()) reorder(AttachmentKind.PHOTO, recordId, photoOrder)
    if (clipOrder.isNotEmpty()) reorder(AttachmentKind.CLIP, recordId, clipOrder)
    return MediaStaging(original = (photoOrder + clipOrder).toSet())
}

/** Deletes what a discard throws away: all of a new record ([staging] `null`), the added ones of an existing one. */
suspend fun RecordAttachments.forget(recordId: String, staging: MediaStaging?) {
    if (staging == null) {
        deleteAll(recordId)
        return
    }
    photos(recordId).first().filter { it.id !in staging.original }.forEach { delete(AttachmentKind.PHOTO, it.id) }
    clips(recordId).first().filter { it.id !in staging.original }.forEach { delete(AttachmentKind.CLIP, it.id) }
}
