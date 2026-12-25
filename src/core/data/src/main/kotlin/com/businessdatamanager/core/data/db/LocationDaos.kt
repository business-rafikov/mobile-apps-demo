package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions") // The queries of locations and of their coordinates.
internal interface LocationDao {
    @Insert
    suspend fun insert(location: LocationEntity)

    @Update
    suspend fun update(location: LocationEntity): Int

    @Insert
    suspend fun insertCoordinates(coordinates: List<LocationCoordinateEntity>)

    @Query("DELETE FROM location_coordinates WHERE location_id = :locationId")
    suspend fun deleteCoordinates(locationId: String)

    @Transaction
    suspend fun create(location: LocationEntity, coordinates: List<LocationCoordinateEntity>) {
        insert(location)
        insertCoordinates(coordinates)
    }

    @Transaction
    suspend fun change(location: LocationEntity, coordinates: List<LocationCoordinateEntity>) {
        update(location)
        deleteCoordinates(location.id)
        insertCoordinates(coordinates)
    }

    @Query("SELECT * FROM locations WHERE id = :id")
    suspend fun byId(id: String): LocationEntity?

    /** Sorted by the locale collator in the UI (claude/main/localization.md §5). */
    @Query("SELECT * FROM locations")
    fun observeAll(): Flow<List<LocationEntity>>

    /** In the order they were taken. */
    @Query("SELECT * FROM location_coordinates WHERE location_id = :locationId ORDER BY taken_at, id")
    suspend fun coordinates(locationId: String): List<LocationCoordinateEntity>

    /** The items, tasks and contacts linked to the location. */
    @Query(
        "SELECT (SELECT COUNT(*) FROM item_locations WHERE location_id = :id) + " +
            "(SELECT COUNT(*) FROM task_locations WHERE location_id = :id) + " +
            "(SELECT COUNT(*) FROM location_contacts WHERE location_id = :id)"
    )
    suspend fun linkedRecordCount(id: String): Int

    @Query("SELECT id FROM locations WHERE id IN (:ids)")
    suspend fun existingIds(ids: List<String>): List<String>

    @Query("SELECT id FROM locations")
    suspend fun allIds(): List<String>

    @Query("DELETE FROM locations WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
internal interface ItemLocationDao {
    @Insert
    suspend fun insert(links: List<ItemLocationEntity>)

    @Query("DELETE FROM item_locations WHERE location_id = :locationId")
    suspend fun deleteForLocation(locationId: String)

    @Transaction
    suspend fun replace(locationId: String, links: List<ItemLocationEntity>) {
        deleteForLocation(locationId)
        insert(links)
    }

    @Query("SELECT item_id FROM item_locations WHERE location_id = :locationId")
    suspend fun itemIds(locationId: String): List<String>

    @Query("SELECT DISTINCT item_id FROM item_locations")
    suspend fun allItemIds(): List<String>

    @Query("DELETE FROM item_locations WHERE item_id = :itemId")
    suspend fun deleteForItem(itemId: String)

    @Query("DELETE FROM item_locations")
    suspend fun deleteAll()
}

@Dao
internal interface TaskLocationDao {
    @Insert
    suspend fun insert(links: List<TaskLocationEntity>)

    @Query("DELETE FROM task_locations WHERE location_id = :locationId")
    suspend fun deleteForLocation(locationId: String)

    @Transaction
    suspend fun replace(locationId: String, links: List<TaskLocationEntity>) {
        deleteForLocation(locationId)
        insert(links)
    }

    @Query("SELECT task_id FROM task_locations WHERE location_id = :locationId")
    suspend fun taskIds(locationId: String): List<String>

    @Query("SELECT location_id FROM task_locations WHERE task_id = :taskId")
    suspend fun locationIds(taskId: String): List<String>
}

@Dao
internal interface LocationContactDao {
    @Insert
    suspend fun insert(links: List<LocationContactEntity>)

    @Query("DELETE FROM location_contacts WHERE location_id = :locationId")
    suspend fun deleteForLocation(locationId: String)

    @Transaction
    suspend fun replace(locationId: String, links: List<LocationContactEntity>) {
        deleteForLocation(locationId)
        insert(links)
    }

    @Query("SELECT contact_id FROM location_contacts WHERE location_id = :locationId")
    suspend fun contactIds(locationId: String): List<String>
}

@Dao
internal interface LocationCategoryDao {
    @Insert
    suspend fun insert(links: List<LocationCategoryEntity>)

    @Query("DELETE FROM location_categories WHERE location_id = :locationId")
    suspend fun deleteForLocation(locationId: String)

    @Transaction
    suspend fun replace(locationId: String, links: List<LocationCategoryEntity>) {
        deleteForLocation(locationId)
        insert(links)
    }

    @Query("SELECT category_id FROM location_categories WHERE location_id = :locationId")
    suspend fun categoryIds(locationId: String): List<String>
}
