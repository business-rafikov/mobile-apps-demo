package com.businessdatamanager.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant

/**
 * `common.db` (`claude/data/common-db.md`). Version bumps only in master, each with a manual `Migration`, an exported
 * schema in `core/data/schemas/` and migration tests; never destructive migration (`claude/main/branches.md`).
 */
@Database(
    entities = [
        PhotoEntity::class,
        AudioEntity::class,
        ContactEntity::class,
        GroupEntity::class,
        ContactGroupEntity::class,
        ItemContactEntity::class,
        TaskEntity::class,
        TaskContactEntity::class,
        TaskItemEntity::class,
        CategoryEntity::class,
        ItemCategoryEntity::class,
        LocationEntity::class,
        LocationCoordinateEntity::class,
        ItemLocationEntity::class,
        TaskLocationEntity::class,
        LocationContactEntity::class,
        LocationCategoryEntity::class,
        DraftEntity::class
    ],
    version = CommonDatabase.VERSION,
    exportSchema = true
)
@TypeConverters(InstantConverter::class)
@Suppress("TooManyFunctions") // One DAO per table and one for the item filter.
internal abstract class CommonDatabase : RoomDatabase() {
    abstract fun photos(): PhotoDao

    abstract fun audio(): AudioDao

    abstract fun contacts(): ContactDao

    abstract fun groups(): GroupDao

    abstract fun contactGroups(): ContactGroupDao

    abstract fun itemContacts(): ItemContactDao

    abstract fun tasks(): TaskDao

    abstract fun taskContacts(): TaskContactDao

    abstract fun taskItems(): TaskItemDao

    abstract fun categories(): CategoryDao

    abstract fun itemCategories(): ItemCategoryDao

    abstract fun locations(): LocationDao

    abstract fun itemLocations(): ItemLocationDao

    abstract fun taskLocations(): TaskLocationDao

    abstract fun locationContacts(): LocationContactDao

    abstract fun locationCategories(): LocationCategoryDao

    abstract fun itemFilter(): ItemFilterDao

    abstract fun drafts(): DraftDao

    companion object {
        const val VERSION = 1

        /** Manual migrations, one per version step; none yet. */
        val MIGRATIONS = emptyArray<androidx.room.migration.Migration>()
    }
}

/** UTC epoch milliseconds (`claude/data/common-db.md`, *Conventions*). */
internal object InstantConverter {
    @TypeConverter
    fun toMillis(value: Instant): Long = value.toEpochMilli()

    @TypeConverter
    fun fromMillis(value: Long): Instant = Instant.ofEpochMilli(value)
}
