package com.businessdatamanager.core.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Whether the databases and attachment files **on disk** are currently encrypted (`claude/features/
 * storage-encryption.md`). Not the user's setting: it describes the files, and only the encryption migration and the
 * encrypted-data cleanup change it. Default: not encrypted.
 */
interface StorageEncryptionState {
    suspend fun isEncrypted(): Boolean

    suspend fun setEncrypted(encrypted: Boolean)
}

/** How far a requested migration is; it survives the end of the process. */
internal enum class MigrationStep {
    /** Copies may exist, but the stored data is untouched: the migration can start over or be given up. */
    REQUESTED,

    /** The verified copies are replacing the originals: this must be finished, never undone. */
    SWAPPING,

    /** The files are changed; the settings that depend on it are not yet. */
    DONE
}

/** @property attempts how often the copying was started, so a migration that always fails cannot block the app */
internal data class PendingMigration(
    val request: MigrationRequest,
    val step: MigrationStep = MigrationStep.REQUESTED,
    val attempts: Int = 0
)

/** Whether "Delete all data" was confirmed and is not finished yet; it survives the end of the process. */
internal interface WipeStore {
    suspend fun isWipeRequested(): Boolean

    suspend fun setWipeRequested(requested: Boolean)
}

/** Keeps the [PendingMigration] in the same file as the [StorageEncryptionState], so both change together. */
internal interface MigrationStore {
    suspend fun pending(): PendingMigration?

    /** @param encrypted also records whether the files on disk are encrypted; `null` = unchanged */
    suspend fun save(pending: PendingMigration?, encrypted: Boolean? = null)
}

/**
 * @param copy a second file with the same content, for a damaged first one ([damagedStorageState]); it is written
 * first, so a confirmed deletion or a started migration is never missing in it
 */
internal class DataStoreStorageEncryptionState(
    private val dataStore: DataStore<Preferences>,
    private val copy: DataStore<Preferences>
) : StorageEncryptionState,
    MigrationStore,
    WipeStore {
    override suspend fun isEncrypted(): Boolean = dataStore.data.first()[ENCRYPTED] ?: false

    override suspend fun setEncrypted(encrypted: Boolean) {
        edit { it[ENCRYPTED] = encrypted }
    }

    override suspend fun pending(): PendingMigration? {
        val prefs = dataStore.data.first()
        val step = MigrationStep.entries.firstOrNull { it.name == prefs[STEP] } ?: return null
        val request = MigrationRequest(
            encrypt = prefs[TARGET] ?: false,
            disallowEncryption = prefs[DISALLOW] ?: false
        )
        return PendingMigration(request, step, prefs[ATTEMPTS] ?: 0)
    }

    override suspend fun save(pending: PendingMigration?, encrypted: Boolean?) {
        edit { prefs ->
            encrypted?.let { prefs[ENCRYPTED] = it }
            if (pending == null) {
                listOf(STEP, TARGET, DISALLOW, ATTEMPTS).forEach { prefs.remove(it) }
            } else {
                prefs[STEP] = pending.step.name
                prefs[TARGET] = pending.request.encrypt
                prefs[DISALLOW] = pending.request.disallowEncryption
                prefs[ATTEMPTS] = pending.attempts
            }
        }
    }

    override suspend fun isWipeRequested(): Boolean = dataStore.data.first()[WIPE] ?: false

    override suspend fun setWipeRequested(requested: Boolean) {
        edit { it[WIPE] = requested }
    }

    private suspend fun edit(change: (MutablePreferences) -> Unit) {
        dataStore.updateData { stored ->
            val changed = stored.toMutablePreferences().also(change).toPreferences()
            copy.updateData { changed }
        }
    }

    /** Stored key names and values are persisted: never rename them. */
    companion object {
        const val FILE = "storage"
        const val COPY_FILE = "storage_copy"
        private val WIPE = booleanPreferencesKey("wipe_requested")
        internal val ENCRYPTED = booleanPreferencesKey("is_encrypted")
        private val STEP = stringPreferencesKey("migration_step")
        private val TARGET = booleanPreferencesKey("migration_encrypt")
        private val DISALLOW = booleanPreferencesKey("migration_disallow")
        private val ATTEMPTS = intPreferencesKey("migration_attempts")
    }
}

/** A damaged copy is empty until the next change writes it again. */
internal val damagedStorageCopy = ReplaceFileCorruptionHandler { emptyPreferences() }

/**
 * A damaged file never becomes readable again: its [copy] replaces it. Without one, the [databases] themselves tell
 * whether they are encrypted. "Not encrypted" is never just assumed: the app would lock the user out of their data.
 */
internal fun damagedStorageState(copy: DataStore<Preferences>, databases: () -> List<File>) =
    ReplaceFileCorruptionHandler {
        // The handler cannot suspend; it runs on an I/O thread, and the copy has a scope of its own.
        val copied = runBlocking { copy.data.first() }
        if (copied.asMap().isEmpty()) {
            preferencesOf(DataStoreStorageEncryptionState.ENCRYPTED to databases().any(::isEncryptedDatabase))
        } else {
            copied
        }
    }

/** Every plain SQLite file starts with the same text; SQLCipher encrypts that too. A missing or empty file is plain. */
private fun isEncryptedDatabase(file: File): Boolean {
    if (!file.exists() || file.length() == 0L) return false
    val start = file.inputStream().use { input -> ByteArray(SQLITE_HEADER.size).also { input.read(it) } }
    return !start.contentEquals(SQLITE_HEADER)
}

private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray()
