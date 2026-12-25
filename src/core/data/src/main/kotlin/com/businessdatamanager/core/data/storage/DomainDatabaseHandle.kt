package com.businessdatamanager.core.data.storage

import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The open domain database (`domain.db`, `claude/main/branches.md`, *Databases across branches*), as `:core:data`
 * sees it. The domain registers its handle in a Hilt set, so `:core:data` can close the database before its files
 * are deleted (*Encrypted-data cleanup*, `claude/features/storage-encryption.md`) without knowing its type.
 */
interface DomainDatabaseHandle {
    /** Closes the database; the domain reopens it on next use. */
    suspend fun close()

    /** Whether the stored file can be read ([RoomDatabase.isIntact]); opens it. */
    suspend fun isIntact(thorough: Boolean): Boolean

    /** Gives the space of deleted rows back to the device, after a cleanup that deleted many ([compact]). */
    suspend fun compact()
}

/** `VACUUM`: rewrites the file without the pages of deleted rows; it needs free space for a second copy. */
suspend fun RoomDatabase.compact() = withContext(Dispatchers.IO) {
    openHelper.writableDatabase.execSQL("VACUUM")
}
