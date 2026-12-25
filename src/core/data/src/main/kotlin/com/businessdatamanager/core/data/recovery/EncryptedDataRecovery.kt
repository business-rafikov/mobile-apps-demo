package com.businessdatamanager.core.data.recovery

import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.AudioService
import com.businessdatamanager.core.data.PhotoService
import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.DomainDatabaseHandle
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import java.io.File

/**
 * Whether encrypted data can still be read (`claude/features/storage-encryption.md`, *Encrypted-data cleanup*).
 *
 * @property deletesStoredData the databases are encrypted: a cleanup deletes all records, contacts, tasks, categories,
 *   drafts, photos and audio clips, not only the saved secrets; the terms acceptance and the export and sharing
 *   history in `system.db` are kept
 */
data class RecoveryStatus(val keyState: KeyState, val isStorageEncrypted: Boolean) {
    /** Encrypted data exists that the keys cannot open: the recovery screen must be shown before anything else. */
    val isNeeded: Boolean = keyState.needsRecovery || (isStorageEncrypted && keyState != KeyState.READY)

    val deletesStoredData: Boolean get() = isStorageEncrypted
}

/** The keys and the secrets encrypted with them; implemented with `KeyManager` and `PasswordVault`. */
internal interface RecoveryKeys {
    suspend fun refresh(): KeyState

    /** Forgets the saved export password, then deletes all keys. */
    suspend fun deleteKeysAndSecrets()
}

/**
 * Checks the keys on app start and, when the user agrees on the recovery screen, deletes every piece of data that
 * can no longer be decrypted. Every step is idempotent, so an interrupted cleanup is simply run again.
 */
class EncryptedDataRecovery internal constructor(
    private val keys: RecoveryKeys,
    private val encryption: StorageEncryptionState,
    private val database: CommonDatabaseSource,
    private val domainDatabases: Set<DomainDatabaseHandle>,
    private val photos: PhotoService,
    private val audio: AudioService,
    private val files: AttachmentFiles,
    private val databaseFiles: () -> List<File>,
    private val diagnostics: Diagnostics,
    private val log: DiagnosticsLog
) {
    /** Runs before any database is opened. */
    suspend fun check(): RecoveryStatus {
        val status = RecoveryStatus(keys.refresh(), encryption.isEncrypted())
        // Entries from before the keys were loaded.
        log.convert()
        return status
    }

    /**
     * Deletes all encrypted data and the keys. With encrypted databases: both database files (every row is encrypted),
     * all photo and audio files and the diagnostics log; with plain databases: only the rows and files of encrypted
     * attachments (left by an interrupted encryption migration). Then the saved export password and the keys.
     * Afterwards the app runs unencrypted with whatever data could be kept.
     */
    suspend fun cleanUp() {
        if (encryption.isEncrypted()) {
            database.close()
            domainDatabases.forEach { it.close() }
            databaseFiles().forEach { it.delete() }
            files.deleteAll(AttachmentKind.PHOTO)
            files.deleteAll(AttachmentKind.AUDIO)
            encryption.setEncrypted(false)
            log.clear()
        } else {
            photos.deleteEncrypted()
            audio.deleteEncrypted()
        }
        keys.deleteKeysAndSecrets()
        diagnostics.event(EVENT_CLEANUP)
    }

    companion object {
        const val EVENT_CLEANUP = "crypto.recovery.cleanup"
    }
}
