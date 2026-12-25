package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.ItemFilterDao
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Which related records the items of a list must have (`claude/features/records.md`, *Filter form*). An empty set does
 * not narrow the list.
 *
 * @property categories a top-level category stands for its sub-categories too
 * @property taskTypes the types of the tasks linked to the item
 */
data class RelatedFilter(
    val contacts: Set<String> = emptySet(),
    val categories: Set<String> = emptySet(),
    val taskTypes: Set<TaskType> = emptySet(),
    val locations: Set<String> = emptySet()
) {
    val isEmpty: Boolean
        get() = contacts.isEmpty() && categories.isEmpty() && taskTypes.isEmpty() && locations.isEmpty()
}

/** Finds the items linked to given common records, for the filter form of the Items list. */
class ItemFilterService internal constructor(private val source: CommonDatabaseSource) {
    /**
     * The items that have at least one chosen record of every kind in use, again after each change of the links; `null`
     * while [filter] is empty.
     */
    fun observeItems(filter: RelatedFilter): Flow<Set<RecordId>?> = flow {
        if (filter.isEmpty) {
            emit(null)
        } else {
            val database = source.database()
            emitAll(
                database.invalidationTracker.createFlow(*TABLES)
                    .map { items(database.itemFilter(), filter) }
                    .distinctUntilChanged()
            )
        }
    }

    private suspend fun items(dao: ItemFilterDao, filter: RelatedFilter): Set<RecordId> = listOfNotNull(
        matches(filter.contacts, dao::itemsOfContacts),
        matches(filter.categories, dao::itemsOfCategories),
        matches(filter.taskTypes.map { it.key }.toSet(), dao::itemsOfTaskTypes),
        matches(filter.locations, dao::itemsOfLocations)
    ).reduce(Set<String>::intersect).map(::RecordId).toSet()

    /** `null` when nothing of the kind is chosen; otherwise the items of any chosen value. */
    private suspend fun matches(chosen: Set<String>, items: suspend (List<String>) -> List<String>): Set<String>? =
        if (chosen.isEmpty()) null else chosen.chunked(CHUNK).flatMap { items(it) }.toSet()

    private companion object {
        /** Values per `IN (…)` query, below SQLite's limit of bound parameters (a query may use them twice). */
        const val CHUNK = 400

        val TABLES =
            arrayOf("item_contacts", "item_categories", "categories", "task_items", "tasks", "item_locations")
    }
}
