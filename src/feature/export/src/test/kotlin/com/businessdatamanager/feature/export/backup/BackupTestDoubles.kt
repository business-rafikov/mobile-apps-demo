package com.businessdatamanager.feature.export.backup

import com.businessdatamanager.core.export.backup.BackupController
import com.businessdatamanager.core.export.backup.BackupState
import com.businessdatamanager.core.settings.AutoLock
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class FakeBackups : BackupController {
    override val state = MutableStateFlow<BackupState>(BackupState.Idle)

    /** The passwords of the started backups. */
    val started = mutableListOf<String?>()

    override fun start(password: CharArray?) {
        started += password?.concatToString()
    }

    override fun cancel() = Unit

    override fun reset() {
        state.value = BackupState.Idle
    }
}

internal class FakeSecuritySettings(encryptBackups: Boolean) : SecuritySettingsRepository {
    override val securitySettings =
        MutableStateFlow(SecuritySettings(allowEncryption = true, encryptBackups = encryptBackups))

    override suspend fun setEncryptBackups(enabled: Boolean) =
        securitySettings.update { it.copy(encryptBackups = enabled) }

    override suspend fun setAppLock(enabled: Boolean) = Unit

    override suspend fun setAutoLock(value: AutoLock) = Unit

    override suspend fun disallowEncryption() = Unit

    override suspend fun confirmReset() = Unit
}
