package com.businessdatamanager.domain.master.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import java.time.Instant

/**
 * The master domain's `domain.db` (`claude/domain/domain-db.md`). Versioned only in this module, each bump with a
 * manual `Migration`, an exported schema in `domain/master/schemas/` and migration tests; never destructive migration
 * (`claude/main/branches.md`, *Databases across branches*).
 */
@Database(entities = [ItemEntity::class], version = MasterDatabase.VERSION, exportSchema = true)
@TypeConverters(InstantConverter::class)
internal abstract class MasterDatabase : RoomDatabase() {
    abstract fun items(): ItemDao

    companion object {
        const val VERSION = 1

        /** Manual migrations, one per version step; none yet. */
        val MIGRATIONS = emptyArray<Migration>()
    }
}

/** UTC epoch milliseconds (`claude/data/common-db.md`, *Conventions*). */
internal object InstantConverter {
    @TypeConverter
    fun toMillis(value: Instant): Long = value.toEpochMilli()

    @TypeConverter
    fun fromMillis(value: Long): Instant = Instant.ofEpochMilli(value)
}
