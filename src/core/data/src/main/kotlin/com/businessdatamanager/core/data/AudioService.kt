package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.AudioEntity
import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.StoredAttachment
import com.businessdatamanager.core.model.domain.AudioPolicy
import java.io.File
import java.io.FileInputStream
import java.nio.channels.SeekableByteChannel
import java.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Stores the audio clips of domain items and tasks (`claude/features/capture.md`, *Audio*; `claude/data/common-db.md`,
 * `audio`), like [PhotoService]. Takes already re-encoded `.m4a` clips; enforces the owner's count and duration limits.
 *
 * @param itemPolicy the domain's limits for items (`null` = the domain has no audio); tasks use [TaskLimits.AUDIO]
 */
@Suppress("TooManyFunctions") // Store, read, order and delete, and what cleanup and exports need.
class AudioService internal constructor(
    private val source: CommonDatabaseSource,
    private val files: AttachmentFiles,
    private val encryption: StorageEncryptionState,
    private val itemPolicy: AudioPolicy?,
    private val clock: Clock
) {
    /**
     * Stores [clip] (the caller keeps and deletes it) as the owner's last clip.
     *
     * @throws AudioNotAllowedException when the owner has no audio or [duration] exceeds the maximum
     * @throws AttachmentLimitException when the owner already has `AudioPolicy.maxCount` clips
     */
    suspend fun add(owner: Owner, clip: File, duration: Duration): StoredAudioClip {
        val limits = audioPolicy(owner, itemPolicy)?.takeIf { duration.isPositive() && duration <= it.maxClipDuration }
            ?: throw AudioNotAllowedException()
        val dao = source.database().audio()
        val count = dao.count(owner.table.key, owner.id)
        if (count >= limits.maxCount) throw AttachmentLimitException()
        val id = Validation.newId()
        val entity = AudioEntity(
            id = id,
            ownerTable = owner.table.key,
            ownerId = owner.id,
            fileName = "$id.$EXTENSION",
            position = count,
            durationMs = duration.inWholeMilliseconds,
            isEncrypted = encryption.isEncrypted(),
            createdAt = clock.instant()
        )
        val stored = StoredAttachment(AttachmentKind.AUDIO, id, entity.ownerId, entity.fileName, entity.isEncrypted)
        files.store(stored) { FileInputStream(clip) }
        var inserted = false
        try {
            dao.insert(entity)
            inserted = true
        } finally {
            if (!inserted) files.delete(AttachmentKind.AUDIO, entity.ownerId, entity.fileName)
        }
        return entity.toModel()
    }

    suspend fun list(owner: Owner): List<StoredAudioClip> =
        source.database().audio().forOwner(owner.table.key, owner.id).map { it.toModel() }

    fun observe(owner: Owner): Flow<List<StoredAudioClip>> = flow {
        source.database().audio().observeForOwner(owner.table.key, owner.id).map { list -> list.map { it.toModel() } }
            .collect { emit(it) }
    }

    /**
     * The plain clip with random access, for playback; the caller closes it. Sequential readers (backup, export) wrap
     * it with `Channels.newInputStream`.
     */
    suspend fun open(clipId: String): SeekableByteChannel {
        val clip = requireNotNull(source.database().audio().byId(clipId)) { "unknown clip" }
        return files.openSeekable(AttachmentKind.AUDIO, clip.ownerId, clip.fileName, clip.id, clip.isEncrypted)
    }

    /** The size of the stored file in bytes; 0 when the clip is gone. */
    suspend fun size(clipId: String): Long = source.database().audio().byId(clipId)?.let {
        files.file(AttachmentKind.AUDIO, it.ownerId, it.fileName).length()
    } ?: 0

    /** [orderedIds] must be exactly the owner's clip IDs, in the new order. */
    suspend fun reorder(owner: Owner, orderedIds: List<String>) {
        val dao = source.database().audio()
        val current = dao.forOwner(owner.table.key, owner.id).map { it.id }
        require(orderedIds.size == current.size && orderedIds.toSet() == current.toSet()) { "not the owner's clips" }
        dao.reorder(orderedIds)
    }

    suspend fun delete(clipId: String) {
        val dao = source.database().audio()
        val clip = dao.byId(clipId) ?: return
        dao.delete(clip.id)
        files.delete(AttachmentKind.AUDIO, clip.ownerId, clip.fileName)
        dao.reorder(dao.forOwner(clip.ownerTable, clip.ownerId).map { it.id })
    }

    suspend fun deleteForOwners(table: OwnerTable, ownerIds: Set<String>) {
        val dao = source.database().audio()
        ownerIds.forEach { ownerId ->
            dao.forOwner(table.key, ownerId).forEach {
                dao.delete(it.id)
                files.delete(AttachmentKind.AUDIO, it.ownerId, it.fileName)
            }
        }
    }

    internal suspend fun ownerIds(table: OwnerTable): Set<String> =
        source.database().audio().ownerIds(table.key).toSet()

    internal suspend fun fileNamesByOwner(): Map<String, Set<String>> =
        source.database().audio().all().groupBy({ it.ownerId }, { it.fileName }).mapValues { it.value.toSet() }

    internal suspend fun deleteEncrypted() {
        val dao = source.database().audio()
        dao.encrypted().forEach {
            dao.delete(it.id)
            files.delete(AttachmentKind.AUDIO, it.ownerId, it.fileName)
        }
    }

    private fun AudioEntity.toModel() = StoredAudioClip(
        id = id,
        owner = Owner(OwnerTable.fromKey(ownerTable), ownerId),
        position = position,
        duration = durationMs.milliseconds,
        createdAt = createdAt
    )

    internal companion object {
        const val EXTENSION = "m4a"
    }
}

/** Items use the domain's limits, tasks the common task limits; contacts have no audio. */
private fun audioPolicy(owner: Owner, itemPolicy: AudioPolicy?): AudioPolicy? = when (owner.table) {
    OwnerTable.ITEMS -> itemPolicy
    OwnerTable.TASKS -> TaskLimits.AUDIO
    OwnerTable.CONTACTS, OwnerTable.LOCATIONS -> null
}
