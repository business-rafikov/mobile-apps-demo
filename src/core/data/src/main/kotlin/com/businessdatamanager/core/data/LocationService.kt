package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.ItemLocationEntity
import com.businessdatamanager.core.data.db.LocationCategoryEntity
import com.businessdatamanager.core.data.db.LocationContactEntity
import com.businessdatamanager.core.data.db.LocationCoordinateEntity
import com.businessdatamanager.core.data.db.LocationEntity
import com.businessdatamanager.core.data.db.TaskLocationEntity
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Places with photos and coordinates (`claude/data/common-db.md`, `locations`, `location_coordinates`). Deleting a
 * location also deletes its coordinates, photos, links ([LocationLinkService]) and draft; linked records stay.
 */
@Suppress("TooManyFunctions") // Create, change, read, delete and what the orphan sweep needs.
class LocationService internal constructor(
    private val source: CommonDatabaseSource,
    private val photos: PhotoService,
    private val drafts: DraftService,
    private val clock: Clock
) {
    /** @param id the ID for the new location; its photos may already be saved under it (save order) */
    suspend fun create(input: LocationInput, id: String = Validation.newId()): Location {
        Validation.requireUuid(id, "id")
        val now = clock.instant()
        val entity = LocationEntity(id, name(input), createdAt = now, updatedAt = now)
        source.database().locations().create(entity, coordinates(id, input))
        drafts.delete(Owner.location(id))
        return entity.toModel()
    }

    /** Replaces the name and the coordinates. */
    suspend fun update(id: String, input: LocationInput): Location {
        val dao = source.database().locations()
        val current = requireNotNull(dao.byId(id)) { "unknown location" }
        val entity = current.copy(name = name(input), updatedAt = clock.instant())
        dao.change(entity, coordinates(id, input))
        drafts.delete(Owner.location(id))
        return entity.toModel()
    }

    suspend fun get(id: String): Location? = source.database().locations().byId(id)?.toModel()

    /** The location's coordinates in the order they were taken. */
    suspend fun coordinatesOf(id: String): List<Coordinates> = source.database().locations().coordinates(id).map {
        Coordinates(BigDecimal(it.latitude), BigDecimal(it.longitude), it.accuracyMeters, it.takenAt, it.id)
    }

    /** Unsorted: the UI sorts with the locale collator. */
    fun observeAll(): Flow<List<Location>> = flow {
        source.database().locations().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    /** How many items, tasks and contacts are linked to the location, for the delete warning. */
    suspend fun linkedRecords(id: String): Int = source.database().locations().linkedRecordCount(id)

    suspend fun delete(id: String) = delete(setOf(id))

    suspend fun deleteAll() = delete(source.database().locations().allIds().toSet())

    internal suspend fun existingIds(candidates: Set<String>): Set<String> =
        source.database().locations().existingIds(candidates.toList()).toSet()

    // The rows first, then their photos and drafts (claude/main/branches.md, save and delete order).
    private suspend fun delete(ids: Set<String>) {
        val dao = source.database().locations()
        ids.forEach { dao.delete(it) }
        photos.deleteForOwners(OwnerTable.LOCATIONS, ids)
        drafts.deleteForOwners(OwnerTable.LOCATIONS, ids)
    }

    private fun name(input: LocationInput) = Validation.text(input.name, Validation.MAX_NAME, "name")

    private fun coordinates(locationId: String, input: LocationInput): List<LocationCoordinateEntity> {
        require(input.coordinates.size <= LocationLimits.COORDINATES) { "too many coordinates" }
        return input.coordinates.map {
            Validation.requireUuid(it.id, "coordinates id")
            require(it.accuracyMeters > 0) { "accuracy must be positive" }
            LocationCoordinateEntity(
                id = it.id,
                locationId = locationId,
                latitude = degrees(it.latitude, Coordinates.MAX_LATITUDE, "latitude"),
                longitude = degrees(it.longitude, Coordinates.MAX_LONGITUDE, "longitude"),
                accuracyMeters = it.accuracyMeters,
                takenAt = it.takenAt
            )
        }
    }

    private fun degrees(value: BigDecimal, max: BigDecimal, name: String): String {
        require(value.abs() <= max) { "$name is out of range" }
        return value.setScale(Coordinates.FRACTION_DIGITS, RoundingMode.HALF_EVEN).toPlainString()
    }

    private fun LocationEntity.toModel() = Location(id, name, createdAt, updatedAt)
}

/**
 * The links of locations (`claude/data/common-db.md`, `item_locations`, `task_locations`, `location_contacts`,
 * `location_categories`). Setting links replaces them in one transaction; records deleted meanwhile are left out.
 */
class LocationLinkService internal constructor(private val source: CommonDatabaseSource) {
    suspend fun itemsOf(id: String): Set<String> = source.database().itemLocations().itemIds(id).toSet()

    suspend fun tasksOf(id: String): Set<String> = source.database().taskLocations().taskIds(id).toSet()

    suspend fun contactsOf(id: String): Set<String> = source.database().locationContacts().contactIds(id).toSet()

    suspend fun categoriesOf(id: String): Set<String> = source.database().locationCategories().categoryIds(id).toSet()

    /** The caller leaves out items the domain no longer has. */
    suspend fun setItems(id: String, itemIds: Set<String>) {
        itemIds.forEach { Validation.requireUuid(it, "item id") }
        source.database().itemLocations().replace(id, itemIds.map { ItemLocationEntity(it, id) })
    }

    suspend fun setTasks(id: String, taskIds: Set<String>) {
        val tasks = source.database().tasks()
        val existing = taskIds.filter { tasks.byId(it) != null }
        source.database().taskLocations().replace(id, existing.map { TaskLocationEntity(it, id) })
    }

    suspend fun setContacts(id: String, contactIds: Set<String>) {
        val contacts = source.database().contacts()
        val existing = contactIds.filter { contacts.byId(it) != null }
        source.database().locationContacts().replace(id, existing.map { LocationContactEntity(id, it) })
    }

    suspend fun setCategories(id: String, categoryIds: Set<String>) {
        val categories = source.database().categories()
        val existing = categoryIds.filter { categories.byId(it) != null }
        source.database().locationCategories().replace(id, existing.map { LocationCategoryEntity(id, it) })
    }

    /** After the domain deleted items (`claude/main/branches.md`); the locations are kept. */
    suspend fun deleteForItems(itemIds: Set<String>) {
        val dao = source.database().itemLocations()
        itemIds.forEach { dao.deleteForItem(it) }
    }

    suspend fun deleteAllItemLinks() = source.database().itemLocations().deleteAll()

    internal suspend fun itemIds(): Set<String> = source.database().itemLocations().allItemIds().toSet()
}
