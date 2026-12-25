package com.businessdatamanager.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * `system.db` (`claude/data/system-db.md`): common data that must survive encryption changes and the encrypted-data
 * cleanup. **Always plain SQLite**: never opened with SQLCipher, never migrated to encryption. Same versioning rules as
 * `common.db` (`claude/main/branches.md`).
 */
@Database(
    entities = [TermsAcceptanceEntity::class, ExportLogEntity::class, SharingLogEntity::class],
    version = SystemDatabase.VERSION,
    exportSchema = true
)
@TypeConverters(InstantConverter::class)
internal abstract class SystemDatabase : RoomDatabase() {
    abstract fun termsAcceptance(): TermsAcceptanceDao

    abstract fun exportLog(): ExportLogDao

    abstract fun sharingLog(): SharingLogDao

    companion object {
        const val VERSION = 1

        /** Manual migrations, one per version step; none yet. */
        val MIGRATIONS = emptyArray<androidx.room.migration.Migration>()
    }
}
