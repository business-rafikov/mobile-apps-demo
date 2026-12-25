package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Query

/** The items linked to common records, for the filter form of the Items list (`ItemFilterService`). */
@Dao
internal interface ItemFilterDao {
    @Query("SELECT DISTINCT item_id FROM item_contacts WHERE contact_id IN (:contactIds)")
    suspend fun itemsOfContacts(contactIds: List<String>): List<String>

    /** With the items of their sub-categories. */
    @Query(
        "SELECT DISTINCT item_id FROM item_categories WHERE category_id IN (:categoryIds) " +
            "OR category_id IN (SELECT id FROM categories WHERE parent_id IN (:categoryIds))"
    )
    suspend fun itemsOfCategories(categoryIds: List<String>): List<String>

    @Query("SELECT DISTINCT item_id FROM item_locations WHERE location_id IN (:locationIds)")
    suspend fun itemsOfLocations(locationIds: List<String>): List<String>

    @Query(
        "SELECT DISTINCT task_items.item_id FROM task_items " +
            "JOIN tasks ON tasks.id = task_items.task_id WHERE tasks.type IN (:types)"
    )
    suspend fun itemsOfTaskTypes(types: List<String>): List<String>
}
