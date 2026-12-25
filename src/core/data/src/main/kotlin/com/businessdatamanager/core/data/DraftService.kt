package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.DraftEntity
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Drafts of items, tasks and contacts (`claude/data/common-db.md`, `drafts`; `claude/features/capture.md`, *Drafts*):
 * one per owner. The values are encoded by the form layer; this service stores them as they are.
 */
class DraftService internal constructor(private val source: CommonDatabaseSource, private val clock: Clock) {
    suspend fun save(owner: Owner, isNew: Boolean, valuesJson: String) {
        Validation.requireLength(valuesJson, Validation.MAX_DRAFT_JSON, "valuesJson")
        source.database().drafts().upsert(DraftEntity(owner.table.key, owner.id, isNew, valuesJson, clock.instant()))
    }

    suspend fun load(owner: Owner): Draft? = source.database().drafts().byOwner(owner.table.key, owner.id)?.toModel()

    /** The drafts of [table], newest first. */
    fun observe(table: OwnerTable): Flow<List<Draft>> = flow {
        source.database().drafts().observe(table.key).map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    suspend fun delete(owner: Owner) = source.database().drafts().delete(owner.table.key, owner.id)

    suspend fun deleteForOwners(table: OwnerTable, ownerIds: Set<String>) {
        val dao = source.database().drafts()
        ownerIds.forEach { dao.delete(table.key, it) }
    }

    suspend fun deleteAll() = source.database().drafts().deleteAll()

    /** Owners of drafts of rows that were already saved; drafts of new rows have no row yet. */
    internal suspend fun savedOwnerIds(table: OwnerTable): Set<String> =
        source.database().drafts().savedOwnerIds(table.key).toSet()

    /** Owners of drafts of rows not saved yet: their photos and clips stay until the draft is saved or discarded. */
    internal suspend fun newOwnerIds(table: OwnerTable): Set<String> =
        source.database().drafts().newOwnerIds(table.key).toSet()

    private fun DraftEntity.toModel() =
        Draft(Owner(OwnerTable.fromKey(ownerTable), ownerId), isNew, valuesJson, updatedAt)
}
