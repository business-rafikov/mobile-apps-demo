package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.PhotoEntity
import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.StoredAttachment
import com.businessdatamanager.core.model.domain.PhotoPolicy
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Stores the photos of domain items and tasks (`claude/features/capture.md`, *Photos*; `claude/data/common-db.md`,
 * `photos`). Takes already processed images (resized, EXIF stripped); never decodes them. Save order: the photos
 * first, the owner second; deletes: the owner first, then [deleteForOwners] (`claude/main/branches.md`).
 *
 * @param itemPolicy the domain's limits for items; tasks use [TaskLimits.PHOTOS], locations [LocationLimits.PHOTOS]
 */
@Suppress("TooManyFunctions") // Store, read, order and delete, and what cleanup and exports need.
class PhotoService internal constructor(
    private val source: CommonDatabaseSource,
    private val files: AttachmentFiles,
    private val encryption: StorageEncryptionState,
    private val itemPolicy: PhotoPolicy,
    private val clock: Clock
) {
    /**
     * Stores [image] (the caller keeps and deletes it) as the owner's last photo.
     *
     * @throws AttachmentLimitException when the owner already has `PhotoPolicy.maxCount` photos
     */
    suspend fun add(owner: Owner, image: File, mimeType: PhotoMimeType): StoredPhoto {
        val dao = source.database().photos()
        val count = dao.count(owner.table.key, owner.id)
        if (count >= photoPolicy(owner, itemPolicy).maxCount) throw AttachmentLimitException()
        val id = Validation.newId()
        val entity = PhotoEntity(
            id = id,
            ownerTable = owner.table.key,
            ownerId = owner.id,
            fileName = "$id.${mimeType.extension}",
            mimeType = mimeType.key,
            position = count,
            isEncrypted = encryption.isEncrypted(),
            createdAt = clock.instant()
        )
        // File first, row second: a crash leaves at most an orphan file, which the orphan sweep removes.
        val stored = StoredAttachment(AttachmentKind.PHOTO, id, entity.ownerId, entity.fileName, entity.isEncrypted)
        files.store(stored) { FileInputStream(image) }
        var inserted = false
        try {
            dao.insert(entity)
            inserted = true
        } finally {
            if (!inserted) files.delete(AttachmentKind.PHOTO, entity.ownerId, entity.fileName)
        }
        return entity.toModel()
    }

    suspend fun list(owner: Owner): List<StoredPhoto> =
        source.database().photos().forOwner(owner.table.key, owner.id).map { it.toModel() }

    fun observe(owner: Owner): Flow<List<StoredPhoto>> = flow {
        source.database().photos().observeForOwner(owner.table.key, owner.id).map { list -> list.map { it.toModel() } }
            .collect { emit(it) }
    }

    /** The plain image; the caller closes the stream. */
    suspend fun open(photoId: String): InputStream {
        val photo = requireNotNull(source.database().photos().byId(photoId)) { "unknown photo" }
        return files.open(AttachmentKind.PHOTO, photo.ownerId, photo.fileName, photo.id, photo.isEncrypted)
    }

    /** The size of the stored file in bytes; 0 when the photo is gone. */
    suspend fun size(photoId: String): Long = source.database().photos().byId(photoId)?.let {
        files.file(AttachmentKind.PHOTO, it.ownerId, it.fileName).length()
    } ?: 0

    /** [orderedIds] must be exactly the owner's photo IDs, in the new order. */
    suspend fun reorder(owner: Owner, orderedIds: List<String>) {
        val dao = source.database().photos()
        val current = dao.forOwner(owner.table.key, owner.id).map { it.id }
        require(orderedIds.size == current.size && orderedIds.toSet() == current.toSet()) { "not the owner's photos" }
        dao.reorder(orderedIds)
    }

    suspend fun delete(photoId: String) {
        val dao = source.database().photos()
        val photo = dao.byId(photoId) ?: return
        dao.delete(photo.id)
        files.delete(AttachmentKind.PHOTO, photo.ownerId, photo.fileName)
        dao.reorder(dao.forOwner(photo.ownerTable, photo.ownerId).map { it.id })
    }

    /** Deletes the photos of deleted owners, rows first, then files. */
    suspend fun deleteForOwners(table: OwnerTable, ownerIds: Set<String>) {
        val dao = source.database().photos()
        ownerIds.forEach { ownerId ->
            dao.forOwner(table.key, ownerId).forEach {
                dao.delete(it.id)
                files.delete(AttachmentKind.PHOTO, it.ownerId, it.fileName)
            }
        }
    }

    internal suspend fun ownerIds(table: OwnerTable): Set<String> =
        source.database().photos().ownerIds(table.key).toSet()

    internal suspend fun fileNamesByOwner(): Map<String, Set<String>> =
        source.database().photos().all().groupBy({ it.ownerId }, { it.fileName }).mapValues { it.value.toSet() }

    /** Rows and files of photos that are encrypted (encrypted-data cleanup with a plain database). */
    internal suspend fun deleteEncrypted() {
        val dao = source.database().photos()
        dao.encrypted().forEach {
            dao.delete(it.id)
            files.delete(AttachmentKind.PHOTO, it.ownerId, it.fileName)
        }
    }

    private fun PhotoEntity.toModel() = StoredPhoto(
        id = id,
        owner = Owner(OwnerTable.fromKey(ownerTable), ownerId),
        mimeType = PhotoMimeType.entries.firstOrNull { it.key == mimeType } ?: PhotoMimeType.JPEG,
        position = position,
        createdAt = createdAt
    )
}

/** Items use the domain's limits, tasks the common task limits; contacts have no photos. */
private fun photoPolicy(owner: Owner, itemPolicy: PhotoPolicy): PhotoPolicy = when (owner.table) {
    OwnerTable.ITEMS -> itemPolicy
    OwnerTable.TASKS -> TaskLimits.PHOTOS
    OwnerTable.LOCATIONS -> LocationLimits.PHOTOS
    OwnerTable.CONTACTS -> throw AttachmentLimitException()
}
