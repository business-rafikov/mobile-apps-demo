package com.businessdatamanager.feature.export.backup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.export.backup.RestorePhase
import com.businessdatamanager.core.export.backup.RestoreProblem
import com.businessdatamanager.core.export.backup.RestoreState
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.ui.component.ProgressPanel
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.export.Failure
import com.businessdatamanager.feature.export.OperationRunning
import com.businessdatamanager.feature.export.PasswordField
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Settings → Data → Restore from backup: choose the file, enter its password, choose how it is restored. */
@Composable
internal fun RestoreScreen(
    navigation: SectionNavigation,
    state: RestoreUiState,
    actions: RestoreActions,
    modifier: Modifier = Modifier
) {
    val run = state.run
    if (run is RestoreState.Running) {
        Restoring(run, actions.cancel, modifier)
        return
    }
    BackupPage(stringResource(R.string.data_restore), navigation, modifier) {
        when (run) {
            is RestoreState.NeedsPassword -> Password(state.password, run.isWrong, actions)

            is RestoreState.Checked -> Mode(run.createdAt, actions.restore)

            is RestoreState.Done -> Done(run.droppedLinks, navigation.onBack)

            else -> {
                (run as? RestoreState.Idle)?.let { Problem(it) }
                if (state.isBlocked) OperationRunning()
                Button(onClick = actions.choose, enabled = !state.isBlocked) {
                    Text(stringResource(R.string.data_restore_choose))
                }
            }
        }
    }
}

/** Nothing else can be opened meanwhile (`claude/features/progress-feedback.md`, *Blocking operations*). */
@Composable
private fun Restoring(run: RestoreState.Running, onCancel: () -> Unit, modifier: Modifier) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { }
    val phase = when (run.progress.phase) {
        RestorePhase.PREPARING -> R.string.export_phase_preparing
        RestorePhase.ATTACHMENTS -> R.string.export_phase_attachments
        RestorePhase.RECORDS -> R.string.export_phase_finishing
    }
    Scaffold(modifier = modifier) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            ProgressPanel(
                phase = stringResource(phase),
                percent = run.progress.percent,
                onCancel = onCancel.takeIf { run.progress.canCancel },
                cancelling = run.cancelling
            )
        }
    }
}

@Composable
private fun Problem(state: RestoreState.Idle) {
    val text = when (state.problem) {
        null -> return
        RestoreProblem.NOT_A_BACKUP -> R.string.data_restore_not_backup
        RestoreProblem.NEWER -> R.string.data_restore_newer
        RestoreProblem.FAILED -> R.string.security_migration_failed
    }
    Failure(state.missingBytes, stringResource(text))
}

@Composable
private fun ColumnScope.Password(password: String, isWrong: Boolean, actions: RestoreActions) {
    var visible by rememberSaveable { mutableStateOf(false) }
    PasswordField(password, actions.setPassword, visible, { visible = it }, isError = isWrong) {
        if (isWrong) {
            Text(
                stringResource(R.string.data_restore_wrong_password),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
            )
        }
    }
    Button(
        onClick = actions.unlock,
        enabled = password.isNotEmpty(),
        modifier = Modifier.align(Alignment.End)
    ) { Text(stringResource(R.string.common_action_ok)) }
}

@Composable
private fun ColumnScope.Mode(createdAt: Instant, onRestore: (RestoreMode) -> Unit) {
    var mode by rememberSaveable { mutableStateOf(RestoreMode.MERGE) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val locale = formattingLocale()
    val created = remember(createdAt, locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
            .format(createdAt.atZone(ZoneId.systemDefault()))
    }
    Column {
        Text(stringResource(R.string.export_file_created), style = MaterialTheme.typography.titleSmall)
        Text(created)
    }
    Column(modifier = Modifier.selectableGroup()) {
        Option(R.string.data_restore_merge, R.string.data_restore_merge_text, mode == RestoreMode.MERGE) {
            mode = RestoreMode.MERGE
        }
        Option(R.string.data_restore_replace, R.string.data_restore_replace_text, mode == RestoreMode.REPLACE) {
            mode = RestoreMode.REPLACE
        }
    }
    Button(onClick = { confirming = true }, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.data_restore))
    }
    if (confirming) {
        ConfirmRestore(
            mode = mode,
            onConfirm = {
                confirming = false
                onRestore(mode)
            },
            onDismiss = { confirming = false }
        )
    }
}

@Composable
private fun Option(title: Int, text: Int, selected: Boolean, onSelect: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
        .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    RadioButton(selected = selected, onClick = null)
    Spacer(Modifier.width(12.dp))
    Column {
        Text(stringResource(title))
        Text(stringResource(text), style = MaterialTheme.typography.bodySmall)
    }
}

/** Also shown before merging: the import cannot be taken back. */
@Composable
internal fun ConfirmRestore(mode: RestoreMode, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val isReplacing = mode == RestoreMode.REPLACE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isReplacing) R.string.data_restore_replace else R.string.data_restore_merge))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isReplacing) Text(stringResource(R.string.data_restore_replace_text))
                Text(stringResource(R.string.security_recovery_dialog_body))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.data_restore)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}

@Composable
private fun ColumnScope.Done(droppedLinks: Int, onClose: () -> Unit) {
    Text(
        stringResource(R.string.data_restore_done),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
    if (droppedLinks > 0) Text(stringResource(R.string.data_restore_links, droppedLinks))
    Button(onClick = onClose, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.common_action_ok))
    }
}
