package com.businessdatamanager.recovery

import com.businessdatamanager.core.crypto.PasswordVault
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import com.businessdatamanager.core.settings.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Brings the settings in line with the stored data after a migration (`claude/features/storage-encryption.md`). Can be
 * repeated: the migration counts as finished only afterwards.
 */
class MigrationSettings @Inject constructor(
    private val settings: SettingsRepository,
    private val security: SecuritySettingsRepository,
    private val vault: PasswordVault
) {
    suspend fun apply(request: MigrationRequest) {
        if (request.disallowEncryption) {
            vault.forgetExportPassword()
            security.disallowEncryption()
        } else if (!request.encrypt || settings.isEncryptionAllowed.first()) {
            // Without the consent, the settings were reset meanwhile: they stay so, and the data stays encrypted.
            settings.setEncryptStoredData(request.encrypt)
        }
    }
}
