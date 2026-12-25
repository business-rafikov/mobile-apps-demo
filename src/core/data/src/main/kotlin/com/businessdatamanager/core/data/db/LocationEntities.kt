package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(tableName = "locations", indices = [Index("name")])
internal data class LocationEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant
)

@Entity(
    tableName = "location_coordinates",
    indices = [Index("location_id")],
    foreignKeys = [
        ForeignKey(
            entity = LocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class LocationCoordinateEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "location_id") val locationId: String,
    /** Plain decimal text with 6 fraction digits (claude/data/common-db.md, `location_coordinates`). */
    val latitude: String,
    val longitude: String,
    @ColumnInfo(name = "accuracy_meters") val accuracyMeters: Int,
    @ColumnInfo(name = "taken_at") val takenAt: Instant
)

@Entity(
    tableName = "item_locations",
    primaryKeys = ["item_id", "location_id"],
    indices = [Index("location_id")],
    foreignKeys = [
        ForeignKey(
            entity = LocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class ItemLocationEntity(
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "location_id") val locationId: String
)

@Entity(
    tableName = "task_locations",
    primaryKeys = ["task_id", "location_id"],
    indices = [Index("location_id")],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = LocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class TaskLocationEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "location_id") val locationId: String
)

@Entity(
    tableName = "location_contacts",
    primaryKeys = ["location_id", "contact_id"],
    indices = [Index("contact_id")],
    foreignKeys = [
        ForeignKey(
            entity = LocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class LocationContactEntity(
    @ColumnInfo(name = "location_id") val locationId: String,
    @ColumnInfo(name = "contact_id") val contactId: String
)

@Entity(
    tableName = "location_categories",
    primaryKeys = ["location_id", "category_id"],
    indices = [Index("category_id")],
    foreignKeys = [
        ForeignKey(
            entity = LocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class LocationCategoryEntity(
    @ColumnInfo(name = "location_id") val locationId: String,
    @ColumnInfo(name = "category_id") val categoryId: String
)
