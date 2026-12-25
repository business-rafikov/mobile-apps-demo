package com.businessdatamanager.core.data.storage

import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import java.io.File

/**
 * Turns on storage encryption while nothing has been stored yet (the onboarding notice,
 * `claude/features/storage-encryption.md`, *Storage encryption*): the keys are generated and every database and file
 * is then created encrypted, so no migration is needed. With existing data it changes nothing; that case is the
 * enable migration of the Security page.
 */
class EmptyStorageEncryption internal constructor(
    /** `KeyManager.generateKeys`; refuses while "Allow encryption" is off. */
    private val generateKeys: suspend () -> Unit,
    private val state: StorageEncryptionState,
    private val databaseFiles: () -> List<File>,
    private val attachmentRoots: () -> List<File>,
    private val log: DiagnosticsLog
) {
    /**
     * @return `true` when storage is now encrypted; `false` when data already exists
     * @throws com.businessdatamanager.core.crypto.EncryptionNotAllowedException while "Allow encryption" is off
     */
    suspend fun enable(): Boolean {
        if (!state.isEncrypted()) {
            val hasData = databaseFiles().any { it.exists() } || attachmentRoots().any { it.walk().any(File::isFile) }
            if (hasData) return false
            generateKeys()
            state.setEncrypted(true)
            log.convert()
        }
        return true
    }
}
