package com.businessdatamanager.feature.export.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.export.backup.BackupPhase
import com.businessdatamanager.core.export.backup.BackupState
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.ProgressPanel
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import com.businessdatamanager.feature.export.Failure
import com.businessdatamanager.feature.export.OperationRunning
import com.businessdatamanager.feature.export.PasswordEntry
import com.businessdatamanager.feature.export.ReadyFile
import com.businessdatamanager.feature.export.SettingsUnreadable
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareSection
import com.businessdatamanager.feature.export.ShareUiState

/** Settings → Data → Create backup: how it is protected, then its progress, then the finished file. */
@Composable
internal fun BackupScreen(
    navigation: SectionNavigation,
    state: BackupUiState,
    actions: BackupActions,
    share: ShareUiState,
    shareActions: ShareActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) = BackupPage(stringResource(R.string.data_backup_create), navigation, modifier, snackbar) {
    when (val run = state.run) {
        is BackupState.Running -> ProgressPanel(
            phase = stringResource(run.progress.phase.label),
            percent = run.progress.percent,
            onCancel = actions.cancel,
            cancelling = run.cancelling
        )

        is BackupState.Ready -> {
            ReadyFile(ZIP, run.backup.size, run.backup.isEncrypted)
            ShareSection(run.backup.size, share, shareActions)
        }

        is BackupState.Failed, BackupState.Idle -> {
            Choices(state, actions)
            if (run is BackupState.Failed) Failure(run.missingBytes)
            Button(onClick = actions.create, enabled = state.canCreate, modifier = Modifier.align(Alignment.End)) {
                IllustratedIcon(Illustration.SAVE, contentDescription = null, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.data_backup_create))
            }
        }
    }
}

@Composable
private fun Choices(state: BackupUiState, actions: BackupActions) {
    Text(stringResource(R.string.data_backup_content))
    Column {
        if (state.encrypt != null) {
            Text(
                stringResource(
                    if (state.encrypt) R.string.export_state_protected else R.string.export_state_unprotected
                )
            )
        }
        TextButton(onClick = actions.openSecurity) { Text(stringResource(R.string.security_title)) }
    }
    if (state.isBlocked) OperationRunning()
    if (!state.isReadable) SettingsUnreadable()
    if (state.encrypt == true) PasswordEntry(state.password, actions.setPassword, actions.generatePassword)
}

/** A scrolling page of the backup or restore. */
@Composable
internal fun BackupPage(
    title: String,
    navigation: SectionNavigation,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null,
    content: @Composable ColumnScope.() -> Unit
) = SectionScaffold(title = title, navigation = navigation, modifier = modifier, snackbar = snackbar) { padding ->
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

private const val ZIP = "ZIP"

private val BackupPhase.label: Int
    get() = when (this) {
        BackupPhase.PREPARING -> R.string.export_phase_preparing
        BackupPhase.ATTACHMENTS -> R.string.export_phase_attachments
        BackupPhase.RECORDS -> R.string.export_phase_records
        BackupPhase.FINISHING -> R.string.export_phase_finishing
    }
