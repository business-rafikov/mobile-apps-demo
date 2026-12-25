package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordWriter
import java.time.Instant
import java.time.ZoneId

/** What deleting one item also deletes, for the confirmation (`claude/features/records.md`, *Delete*). */
data class RecordDeletionImpact(val photos: Int, val clips: Int)

/** Deleting domain items from the screens (`claude/features/records.md`, *Delete*). */
interface ItemDeleter {
    suspend fun impact(id: RecordId): RecordDeletionImpact

    /** @return the IDs that were actually deleted */
    suspend fun delete(ids: Set<RecordId>): Set<RecordId>
}

/**
 * Deletes domain items with everything common that belongs to them (`claude/features/records.md`, *Delete*): the
 * domain deletes the items first, then their photos, audio clips, links to common records and drafts go, keyed
 * by the IDs the domain reports as deleted (`claude/main/branches.md`, *Databases across branches*). A crash in between
 * leaves only what the orphan sweep removes.
 */
@Suppress("LongParameterList") // One parameter per kind of data that goes with an item.
class RecordDeleter internal constructor(
    private val photos: PhotoService,
    private val audio: AudioService,
    private val itemCategories: ItemCategoryService,
    private val itemContacts: ItemContactService,
    private val taskLinks: TaskLinkService,
    private val locationLinks: LocationLinkService,
    private val drafts: DraftService,
    private val records: RecordWriter
) : ItemDeleter {
    override suspend fun impact(id: RecordId): RecordDeletionImpact {
        val owner = Owner.item(id)
        return RecordDeletionImpact(photos.list(owner).size, audio.list(owner).size)
    }

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> {
        if (ids.isEmpty()) return emptySet()
        return records.delete(ids).also { deleteBelongings(it) }
    }

    /** Retention: deletes the items whose retention date is before [cutoff] ([RecordWriter.deleteExpired]). */
    suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId> =
        records.deleteExpired(cutoff, zone).also { deleteBelongings(it) }

    private suspend fun deleteBelongings(deleted: Set<RecordId>) {
        if (deleted.isEmpty()) return
        val owners = deleted.map { it.value }.toSet()
        photos.deleteForOwners(OwnerTable.ITEMS, owners)
        audio.deleteForOwners(OwnerTable.ITEMS, owners)
        itemCategories.deleteForItems(deleted)
        itemContacts.deleteForItems(owners)
        taskLinks.deleteForItems(owners)
        locationLinks.deleteForItems(owners)
        drafts.deleteForOwners(OwnerTable.ITEMS, owners)
    }
}
