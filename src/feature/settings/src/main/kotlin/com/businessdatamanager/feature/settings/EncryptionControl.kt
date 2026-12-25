package com.businessdatamanager.feature.settings

import com.businessdatamanager.core.crypto.KeyManager
import com.businessdatamanager.core.crypto.PasswordVault
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.data.storage.StorageEncryptionMigration
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.settings.ExportSettingsRepository
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** What the Security settings do beyond storing a value (`claude/features/storage-encryption.md`). */
internal interface EncryptionControl {
    val hasSavedPassword: Flow<Boolean>

    /** Asks for the stored data to be encrypted or decrypted at the next app start. */
    suspend fun requestStorage(encrypt: Boolean)

    /** Turns "Allow encryption" off. @return `true` when the app must restart to decrypt the stored data first */
    suspend fun disallow(): Boolean

    /** @throws IllegalStateException when the keys for the saved password cannot be created */
    suspend fun setRememberPassword(remember: Boolean)

    suspend fun forgetPassword()
}

internal class DefaultEncryptionControl @Inject constructor(
    private val keys: KeyManager,
    private val vault: PasswordVault,
    private val storage: StorageEncryptionState,
    private val migration: StorageEncryptionMigration,
    private val exports: ExportSettingsRepository,
    private val security: SecuritySettingsRepository
) : EncryptionControl {
    override val hasSavedPassword: Flow<Boolean> = vault.hasSavedPassword

    override suspend fun requestStorage(encrypt: Boolean) = migration.request(MigrationRequest(encrypt))

    override suspend fun disallow(): Boolean {
        if (storage.isEncrypted()) {
            migration.request(MigrationRequest(encrypt = false, disallowEncryption = true))
            return true
        }
        vault.forgetExportPassword()
        security.disallowEncryption()
        keys.deleteKeys()
        return false
    }

    override suspend fun setRememberPassword(remember: Boolean) {
        if (remember) keys.generateKeys() else forgetPassword()
        exports.update { it.copy(rememberPassword = remember) }
    }

    /** The keys stay while "Remember export password" or the stored data needs them. */
    override suspend fun forgetPassword() = vault.forgetExportPassword()
}

@Module
@InstallIn(SingletonComponent::class)
internal interface EncryptionControlModule {
    @Binds
    fun bindEncryptionControl(control: DefaultEncryptionControl): EncryptionControl
}
