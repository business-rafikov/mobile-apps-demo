package com.businessdatamanager.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.businessdatamanager.core.data.AttachmentLimitException
import com.businessdatamanager.core.data.AudioNotAllowedException
import com.businessdatamanager.core.data.AudioService
import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.data.LocationLimits
import com.businessdatamanager.core.data.Owner
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.PhotoMimeType
import com.businessdatamanager.core.data.PhotoService
import com.businessdatamanager.core.data.StoredAudioClip
import com.businessdatamanager.core.data.StoredPhoto
import com.businessdatamanager.core.data.TaskLimits
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.media.processing.AudioProcessor
import com.businessdatamanager.core.media.processing.AudioResult
import com.businessdatamanager.core.media.processing.PhotoProcessor
import com.businessdatamanager.core.media.processing.TempFiles
import com.businessdatamanager.core.media.scan.ScanDecodeResult
import com.businessdatamanager.core.media.scan.ScanImageReader
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.ScanFormat
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import java.nio.channels.SeekableByteChannel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** How adding a photo or clip ended; each outcome but [ADDED] has its own message. */
enum class AttachmentOutcome { ADDED, LIMIT_REACHED, TOO_LONG, UNREADABLE, STORAGE_FULL, SPACE_LOW }

/**
 * The free space needed before a photo or clip is taken, recorded or picked: enough for the camera's picture or the
 * longest recording, its processed copy and the stored file (`claude/main/robustness.md`, *Low storage & I/O errors*).
 */
const val ATTACHMENT_SPACE_BYTES = 30_000_000L

/** A temp file for the system camera: [path] for later processing, [uri] for the camera to write to. */
data class CameraTarget(val path: String, val uri: Uri)

/**
 * The photos and audio clips of the rows of one table, e.g. the item or task of a form
 * (`claude/features/capture.md`). Photos and clips are processed, then stored by the common services under the
 * record's ID before the record exists; its draft keeps them from the orphan sweep
 * (`claude/data/common-db.md`, `photos`).
 */
interface RecordAttachments {
    /** Whether [ATTACHMENT_SPACE_BYTES] are free. */
    suspend fun hasSpace(): Boolean

    fun photos(recordId: String): Flow<List<StoredPhoto>>

    fun clips(recordId: String): Flow<List<StoredAudioClip>>

    suspend fun addPhoto(recordId: String, source: Uri): AttachmentOutcome

    suspend fun addPickedClip(recordId: String, source: Uri): AttachmentOutcome

    /** Adds a clip recorded in the app; [recording] is deleted afterwards. */
    suspend fun addRecording(recordId: String, recording: File): AttachmentOutcome

    suspend fun thumbnail(photoId: String, maxEdgePx: Int): Bitmap?

    suspend fun openClip(clipId: String): SeekableByteChannel

    suspend fun reorder(kind: AttachmentKind, recordId: String, orderedIds: List<String>)

    suspend fun delete(kind: AttachmentKind, id: String)

    /** Deletes every photo and clip of a record that will not be saved. */
    suspend fun deleteAll(recordId: String)
}

/** Photos or audio clips. */
enum class AttachmentKind { PHOTO, CLIP }

/** The camera's temp files and reading codes from pictures (`claude/features/scanned-codes.md`). */
interface PictureInput {
    fun cameraTarget(): CameraTarget

    fun deleteTemp(path: String)

    /** Reads the code of a `QR` or `BARCODE` field from a picture; the picture is never stored. */
    suspend fun readCode(field: FieldDefinition, source: Uri): ScanDecodeResult
}

internal class PlatformPictureInput @Inject constructor(@ApplicationContext context: Context) : PictureInput {
    private val tempFiles = TempFiles(context)
    private val scanReader = ScanImageReader(context.contentResolver, Dispatchers.Default)

    override fun cameraTarget(): CameraTarget = tempFiles.newFile(CAMERA_EXTENSION).let {
        CameraTarget(it.absolutePath, tempFiles.shareable(it))
    }

    override fun deleteTemp(path: String) {
        File(path).delete()
    }

    override suspend fun readCode(field: FieldDefinition, source: Uri): ScanDecodeResult = when (field.type) {
        FieldType.QR -> scanReader.readQr(source)
        else -> scanReader.readBarcode(source, field.constraints.barcodeFormats ?: ScanFormat.LINEAR)
    }

    private companion object {
        const val CAMERA_EXTENSION = "jpg"
    }
}

/** The photo and clip limits of a form's record; [audio] `null` = no clips. */
data class AttachmentLimits(val photos: PhotoPolicy, val audio: AudioPolicy?)

/** The attachments of the rows of each table: domain items with the domain's limits, common records with their own. */
interface AttachmentsOf {
    fun table(table: OwnerTable): RecordAttachments

    fun limits(table: OwnerTable): AttachmentLimits
}

internal class ServiceAttachmentsOf @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val photoService: PhotoService,
    private val audioService: AudioService,
    private val config: DomainConfig,
    private val freeSpace: FreeSpace,
    private val thumbnails: ThumbnailCache
) : AttachmentsOf {
    override fun table(table: OwnerTable) =
        ServiceRecordAttachments(context, photoService, audioService, table, limits(table), freeSpace, thumbnails)

    override fun limits(table: OwnerTable): AttachmentLimits = when (table) {
        OwnerTable.ITEMS -> AttachmentLimits(config.photoPolicy, config.audioPolicy)
        OwnerTable.TASKS -> AttachmentLimits(TaskLimits.PHOTOS, TaskLimits.AUDIO)
        OwnerTable.LOCATIONS -> AttachmentLimits(LocationLimits.PHOTOS, null)
        OwnerTable.CONTACTS -> AttachmentLimits(PhotoPolicy.NONE, null)
    }
}

@Suppress("TooManyFunctions") // One function per action of the contract.
internal class ServiceRecordAttachments(
    context: Context,
    private val photoService: PhotoService,
    private val audioService: AudioService,
    private val table: OwnerTable,
    private val limits: AttachmentLimits,
    private val freeSpace: FreeSpace,
    private val thumbnails: ThumbnailCache
) : RecordAttachments {
    private val tempFiles = TempFiles(context)
    private val photoProcessor = PhotoProcessor(context.contentResolver, tempFiles, Dispatchers.Default)
    private val audioProcessor = AudioProcessor(context.contentResolver, tempFiles, Dispatchers.Default)

    override suspend fun hasSpace() = withContext(Dispatchers.IO) { freeSpace.bytes() >= ATTACHMENT_SPACE_BYTES }

    override fun photos(recordId: String) = photoService.observe(owner(recordId))

    override fun clips(recordId: String) = audioService.observe(owner(recordId))

    override suspend fun addPhoto(recordId: String, source: Uri): AttachmentOutcome = adding {
        if (!hasSpace()) return@adding AttachmentOutcome.SPACE_LOW
        val processed = photoProcessor.process(source, limits.photos) ?: return@adding AttachmentOutcome.UNREADABLE
        try {
            photoService.add(owner(recordId), processed, PhotoMimeType.JPEG)
            AttachmentOutcome.ADDED
        } finally {
            processed.delete()
        }
    }

    override suspend fun addPickedClip(recordId: String, source: Uri): AttachmentOutcome = adding {
        if (!hasSpace()) return@adding AttachmentOutcome.SPACE_LOW
        val policy = limits.audio ?: return@adding AttachmentOutcome.UNREADABLE
        storeClip(audioService, owner(recordId), audioProcessor.processPicked(source, policy.maxClipDuration))
    }

    override suspend fun addRecording(recordId: String, recording: File): AttachmentOutcome = try {
        adding {
            val policy = limits.audio ?: return@adding AttachmentOutcome.UNREADABLE
            storeClip(audioService, owner(recordId), audioProcessor.processRecorded(recording, policy.maxClipDuration))
        }
    } finally {
        recording.delete()
    }

    override suspend fun thumbnail(photoId: String, maxEdgePx: Int): Bitmap? =
        thumbnails.get(photoId, maxEdgePx) { decode(photoId, maxEdgePx) }

    private suspend fun decode(photoId: String, maxEdgePx: Int): Bitmap? = withContext(Dispatchers.IO) {
        // Stored photos are at most PhotoPolicy.maxLongEdgePx; decoding them once at a power-of-two sample is enough.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        photoService.open(photoId).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = PhotoProcessor.sampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
        }
        photoService.open(photoId).use { BitmapFactory.decodeStream(it, null, options) }
    }

    override suspend fun openClip(clipId: String): SeekableByteChannel = audioService.open(clipId)

    override suspend fun reorder(kind: AttachmentKind, recordId: String, orderedIds: List<String>) = when (kind) {
        AttachmentKind.PHOTO -> photoService.reorder(owner(recordId), orderedIds)
        AttachmentKind.CLIP -> audioService.reorder(owner(recordId), orderedIds)
    }

    override suspend fun delete(kind: AttachmentKind, id: String) = when (kind) {
        AttachmentKind.PHOTO -> photoService.delete(id).also { thumbnails.remove(id) }
        AttachmentKind.CLIP -> audioService.delete(id)
    }

    override suspend fun deleteAll(recordId: String) {
        photoService.deleteForOwners(table, setOf(recordId))
        thumbnails.clear()
        audioService.deleteForOwners(table, setOf(recordId))
    }

    private fun owner(recordId: String) = Owner(table, recordId)
}

private suspend fun storeClip(audioService: AudioService, owner: Owner, result: AudioResult): AttachmentOutcome =
    when (result) {
        AudioResult.TooLong -> AttachmentOutcome.TOO_LONG

        AudioResult.Unreadable -> AttachmentOutcome.UNREADABLE

        is AudioResult.Done -> try {
            audioService.add(owner, result.file, result.duration)
            AttachmentOutcome.ADDED
        } finally {
            result.file.delete()
        }
    }

/** Maps the services' limits and storage errors to outcomes (`claude/main/robustness.md`). */
private suspend fun adding(block: suspend () -> AttachmentOutcome): AttachmentOutcome = try {
    block()
} catch (_: AttachmentLimitException) {
    AttachmentOutcome.LIMIT_REACHED
} catch (_: AudioNotAllowedException) {
    AttachmentOutcome.TOO_LONG
} catch (e: IOException) {
    if (e.isStorageFull()) AttachmentOutcome.STORAGE_FULL else AttachmentOutcome.UNREADABLE
}

@Module
@InstallIn(SingletonComponent::class)
internal interface AttachmentsModule {
    @Binds
    fun bindAttachments(attachments: ServiceAttachmentsOf): AttachmentsOf

    @Binds
    fun bindPictureInput(input: PlatformPictureInput): PictureInput

    companion object {
        /** The attachments of the domain's items. */
        @Provides
        fun provideItemAttachments(attachments: AttachmentsOf): RecordAttachments = attachments.table(OwnerTable.ITEMS)
    }
}
