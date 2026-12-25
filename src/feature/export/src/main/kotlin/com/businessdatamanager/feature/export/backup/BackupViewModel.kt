package com.businessdatamanager.feature.export.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.export.ExportRunner
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.export.backup.BackupController
import com.businessdatamanager.core.export.backup.BackupState
import com.businessdatamanager.core.settings.ExportSettingsRepository
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import com.businessdatamanager.core.share.FileSharer
import com.businessdatamanager.core.share.ShareMessage
import com.businessdatamanager.core.share.ShareTexts
import com.businessdatamanager.core.share.SharedFile
import com.businessdatamanager.feature.export.ExportPassword
import com.businessdatamanager.feature.export.SharingViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * @property encrypt "Encrypt backups" is on, so a password is asked; `null` while the setting loads or cannot be read
 * @property isReadable `false` = the settings cannot be read now
 * @property isBlocked another long operation runs
 */
internal data class BackupUiState(
    val encrypt: Boolean? = null,
    val password: String = "",
    val isBlocked: Boolean = false,
    val run: BackupState = BackupState.Idle,
    val isReadable: Boolean = true
) {
    val canCreate: Boolean
        get() = encrypt != null && !isBlocked && (!encrypt || password.length >= ExportPassword.MIN_LENGTH)
}

/** Creates a backup (`claude/data/data-lifecycle.md`, *Backup & restore*); its password is never remembered. */
@HiltViewModel
internal class BackupViewModel @Inject constructor(
    private val backups: BackupController,
    private val settings: SecuritySettingsRepository,
    operations: LongOperations
) : ViewModel() {
    private val password = MutableStateFlow("")

    val state: StateFlow<BackupUiState> = combine(
        settings.securitySettings,
        password,
        operations.running,
        backups.state
    ) { settings, password, running, run ->
        val isBlocked = running != null && running != LongOperation.BACKUP
        BackupUiState(
            settings.encryptBackups.takeIf { settings.isReadable },
            password,
            isBlocked,
            run,
            settings.isReadable
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BackupUiState(run = backups.state.value))

    fun setPassword(value: String) {
        password.value = value
    }

    fun generatePassword() {
        password.value = ExportPassword.generate()
    }

    fun create() {
        if (!state.value.canCreate) return
        viewModelScope.launch {
            // Never unprotected while the setting is on, whatever the screen showed.
            val saved = settings.securitySettings.first()
            if (!saved.isReadable) return@launch
            val encrypt = saved.encryptBackups
            val chosen = password.value
            if (encrypt && chosen.length < ExportPassword.MIN_LENGTH) return@launch
            backups.start(chosen.toCharArray().takeIf { encrypt })
            password.value = ""
        }
    }

    fun cancel() = backups.cancel()

    /** The screen was closed: the next one starts with a new backup. */
    override fun onCleared() = backups.reset()
}

/** Sends and saves the finished backup; the email names only the app and the date. */
@HiltViewModel
internal class BackupShareViewModel @Inject constructor(
    private val backups: BackupController,
    private val settings: ExportSettingsRepository,
    private val texts: ShareTexts,
    sharer: FileSharer
) : SharingViewModel(
    sharer,
    backups.state.map { state -> ExportRunner.ZIP_MIME_TYPE.takeIf { state is BackupState.Ready } }
) {
    override suspend fun file(): SharedFile? {
        val backup = (backups.state.value as? BackupState.Ready)?.backup ?: return null
        val language = Locale.getDefault()
        return SharedFile(
            file = backup.file,
            mimeType = ExportRunner.ZIP_MIME_TYPE,
            kind = SharedItemKind.BACKUP,
            isEncrypted = backup.isEncrypted,
            message = ShareMessage(
                subject = texts.subject(language, language, LocalDate.now()),
                body = null,
                recipient = settings.exportSettings.first().emailRecipient
            )
        )
    }

    override fun createAgain() = backups.reset()
}
