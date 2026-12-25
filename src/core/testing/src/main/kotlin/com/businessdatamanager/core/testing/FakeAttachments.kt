package com.businessdatamanager.core.testing

import android.graphics.Bitmap
import android.net.Uri
import com.businessdatamanager.core.data.Owner
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.PhotoMimeType
import com.businessdatamanager.core.data.StoredAudioClip
import com.businessdatamanager.core.data.StoredPhoto
import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.media.AttachmentOutcome
import com.businessdatamanager.core.media.CameraTarget
import com.businessdatamanager.core.media.PictureInput
import com.businessdatamanager.core.media.RecordAttachments
import com.businessdatamanager.core.media.scan.ScanDecodeResult
import com.businessdatamanager.core.model.field.FieldDefinition
import java.io.File
import java.nio.channels.SeekableByteChannel
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Keeps photos and clips in memory; [nextOutcome] decides how the next add ends.
 *
 * @param table the table of the records the photos and clips belong to
 */
@Suppress("TooManyFunctions") // One function per member of the two contracts.
class FakeAttachments(private val drafts: FakeDrafts, private val table: OwnerTable) :
    RecordAttachments,
    PictureInput {
    val photos = MutableStateFlow<Map<String, List<StoredPhoto>>>(emptyMap())
    val clips = MutableStateFlow<Map<String, List<StoredAudioClip>>>(emptyMap())
    var nextOutcome = AttachmentOutcome.ADDED
    var codeResult: ScanDecodeResult = ScanDecodeResult.NotFound
    val deletedTemps = mutableListOf<String>()
    var spaceIsLeft = true

    override suspend fun hasSpace() = spaceIsLeft

    /** Whether a draft existed when each photo was added (the orphan sweep keeps attachments only then). */
    val draftExistedOnAdd = mutableListOf<Boolean>()

    override fun photos(recordId: String): Flow<List<StoredPhoto>> = photos.map { it[recordId].orEmpty() }

    override fun clips(recordId: String): Flow<List<StoredAudioClip>> = clips.map { it[recordId].orEmpty() }

    override fun cameraTarget() =
        CameraTarget("/tmp/camera-${deletedTemps.size}.jpg", Uri.parse("content://test/camera"))

    override fun deleteTemp(path: String) {
        deletedTemps += path
    }

    override suspend fun addPhoto(recordId: String, source: Uri): AttachmentOutcome {
        draftExistedOnAdd += drafts.stored.containsKey(recordId)
        if (nextOutcome == AttachmentOutcome.ADDED) {
            val owner = Owner(table, recordId)
            photos.value = photos.value + (
                recordId to photos.value[recordId].orEmpty() +
                    StoredPhoto(
                        "p${photos.value.values.sumOf {
                            it.size
                        }}",
                        owner,
                        PhotoMimeType.JPEG,
                        0,
                        Instant.EPOCH
                    )
                )
        }
        return nextOutcome
    }

    override suspend fun addPickedClip(recordId: String, source: Uri) = nextOutcome

    override suspend fun addRecording(recordId: String, recording: File) = nextOutcome

    override suspend fun thumbnail(photoId: String, maxEdgePx: Int): Bitmap? = null

    override suspend fun openClip(clipId: String): SeekableByteChannel = error("not used")

    override suspend fun reorder(kind: AttachmentKind, recordId: String, orderedIds: List<String>) {
        if (kind != AttachmentKind.PHOTO) return
        val byId = photos.value[recordId].orEmpty().associateBy { it.id }
        photos.value = photos.value + (recordId to orderedIds.map { byId.getValue(it) })
    }

    override suspend fun delete(kind: AttachmentKind, id: String) {
        if (kind == AttachmentKind.PHOTO) {
            photos.value = photos.value.mapValues { (_, list) -> list.filterNot { it.id == id } }
        }
    }

    /** Stores a photo of [recordId] directly, as if it had been saved earlier. */
    fun storedPhoto(recordId: String, id: String) {
        val photo = StoredPhoto(id, Owner(table, recordId), PhotoMimeType.JPEG, 0, Instant.EPOCH)
        photos.value = photos.value + (recordId to photos.value[recordId].orEmpty() + photo)
    }

    override suspend fun deleteAll(recordId: String) {
        photos.value = photos.value - recordId
        clips.value = clips.value - recordId
    }

    override suspend fun readCode(field: FieldDefinition, source: Uri) = codeResult
}
