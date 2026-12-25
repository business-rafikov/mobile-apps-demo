package com.businessdatamanager.core.data.storage

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.businessdatamanager.core.crypto.KeyManager
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.crypto.KeyUnavailableException
import java.io.File
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** The databases are encrypted, but the keys are [state] (not READY): the recovery screen must run first. */
class StorageLockedException(val state: KeyState, cause: Throwable? = null) : IllegalStateException(cause)

/**
 * Opens `common.db` and `domain.db` (`claude/main/branches.md`): plain SQLite while storage encryption is off,
 * SQLCipher with the data key while it is on (`claude/features/storage-encryption.md`). Never destructive migration,
 * and a damaged file is never deleted ([StoredDataCheck]).
 *
 * @param onDamaged a plain database reported a damaged file
 */
class DatabaseOpener internal constructor(
    private val context: Context,
    private val keys: KeyManager,
    private val state: StorageEncryptionState,
    private val onDamaged: () -> Unit
) {
    /** @throws StorageLockedException when the databases are encrypted and the keys are not ready */
    suspend fun <T : RoomDatabase> open(
        type: Class<T>,
        name: String,
        migrations: Array<Migration>,
        callback: RoomDatabase.Callback? = null
    ): T {
        val builder = Room.databaseBuilder(context, type, name).addMigrations(*migrations)
        callback?.let(builder::addCallback)
        if (state.isEncrypted()) {
            val key = try {
                keys.dataKey()
            } catch (e: KeyUnavailableException) {
                throw StorageLockedException(e.state, e)
            }
            loadSqlCipher()
            // The factory keeps the key for reopening; it lives as long as the database object.
            builder.openHelperFactory(SupportOpenHelperFactory(key))
        } else {
            builder.openHelperFactory(KeepingOpenHelperFactory(onDamaged))
        }
        return builder.build()
    }

    /** The database file and its WAL, shared-memory and journal files. */
    fun files(name: String): List<File> = SUFFIXES.map { context.getDatabasePath("$name$it") }

    companion object {
        /** File names of the databases that follow the storage encryption (`claude/main/branches.md`). */
        const val COMMON_DB = "common.db"
        const val DOMAIN_DB = "domain.db"

        /** Always plain, never opened through [open] (`claude/data/system-db.md`). */
        const val SYSTEM_DB = "system.db"

        private val SUFFIXES = listOf("", "-wal", "-shm", "-journal")

        @Volatile
        private var sqlCipherLoaded = false

        internal fun loadSqlCipher() {
            if (!sqlCipherLoaded) {
                System.loadLibrary("sqlcipher")
                sqlCipherLoaded = true
            }
        }
    }
}
