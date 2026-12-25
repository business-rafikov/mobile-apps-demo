package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordReader
import java.time.Clock
import java.time.Duration

/** What one sweep removed: owners (items, tasks and locations) that no longer exist, and files without a row. */
data class SweepResult(val deletedOwners: Int, val deletedFiles: Int)

/**
 * Removes what belongs to items, tasks or locations that no longer exist, and files without a row
 * (`claude/main/branches.md`, *Databases across branches*; `claude/data/common-db.md`). Covers crashes between the
 * owner and the attachment steps. Files younger than [GRACE] are kept: an `add` may be between writing the file and
 * inserting its row. Owners with a draft of a new row are kept: their photos and clips are added before the row is
 * saved (decided 2026-10-07).
 */
@Suppress("LongParameterList") // One parameter per kind of data the sweep covers.
class OrphanSweep internal constructor(
    private val photos: PhotoService,
    private val audio: AudioService,
    private val itemCategories: ItemCategoryService,
    private val itemContacts: ItemContactService,
    private val taskLinks: TaskLinkService,
    private val locationLinks: LocationLinkService,
    private val drafts: DraftService,
    private val tasks: TaskService,
    private val locations: LocationService,
    private val files: AttachmentFiles,
    private val clock: Clock
) {
    suspend fun run(records: RecordReader): SweepResult {
        val goneItems = goneItems(records)
        photos.deleteForOwners(OwnerTable.ITEMS, goneItems)
        audio.deleteForOwners(OwnerTable.ITEMS, goneItems)
        itemCategories.deleteForItems(goneItems.map(::RecordId).toSet())
        itemContacts.deleteForItems(goneItems)
        taskLinks.deleteForItems(goneItems)
        locationLinks.deleteForItems(goneItems)
        drafts.deleteForOwners(OwnerTable.ITEMS, goneItems)

        val taskOwners = photos.ownerIds(OwnerTable.TASKS) + audio.ownerIds(OwnerTable.TASKS) +
            drafts.savedOwnerIds(OwnerTable.TASKS)
        val goneTasks = (taskOwners - drafts.newOwnerIds(OwnerTable.TASKS)).let { it - tasks.existingIds(it) }
        photos.deleteForOwners(OwnerTable.TASKS, goneTasks)
        audio.deleteForOwners(OwnerTable.TASKS, goneTasks)
        drafts.deleteForOwners(OwnerTable.TASKS, goneTasks)

        val goneLocations = goneLocations()
        photos.deleteForOwners(OwnerTable.LOCATIONS, goneLocations)
        drafts.deleteForOwners(OwnerTable.LOCATIONS, goneLocations)

        val deletedFiles = sweepFiles(AttachmentKind.PHOTO, photos.fileNamesByOwner()) +
            sweepFiles(AttachmentKind.AUDIO, audio.fileNamesByOwner())
        return SweepResult(goneItems.size + goneTasks.size + goneLocations.size, deletedFiles)
    }

    private suspend fun goneItems(records: RecordReader): Set<String> {
        val referenced = photos.ownerIds(OwnerTable.ITEMS) + audio.ownerIds(OwnerTable.ITEMS) +
            itemCategories.itemIds() + itemContacts.itemIds() + taskLinks.itemIds() +
            locationLinks.itemIds() + drafts.savedOwnerIds(OwnerTable.ITEMS)
        val ids = (referenced - drafts.newOwnerIds(OwnerTable.ITEMS)).map(::RecordId).toSet()
        return (ids - records.existingIds(ids)).map { it.value }.toSet()
    }

    private suspend fun goneLocations(): Set<String> {
        val owners = photos.ownerIds(OwnerTable.LOCATIONS) + drafts.savedOwnerIds(OwnerTable.LOCATIONS)
        return (owners - drafts.newOwnerIds(OwnerTable.LOCATIONS)).let { it - locations.existingIds(it) }
    }

    private fun sweepFiles(kind: AttachmentKind, known: Map<String, Set<String>>): Int {
        val cutoff = clock.millis() - GRACE.toMillis()
        val orphans = files.listAll(kind).filter { (ownerId, file) ->
            file.name !in known[ownerId].orEmpty() && file.lastModified() < cutoff
        }
        orphans.forEach { (_, file) -> file.delete() }
        files.deleteEmptyFolders(kind)
        return orphans.size
    }

    companion object {
        val GRACE: Duration = Duration.ofHours(1)
    }
}
