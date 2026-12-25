package com.businessdatamanager.feature.export

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.export.ExportPhase
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.ui.R as UiR
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.component.ProgressCount
import com.businessdatamanager.core.ui.component.ProgressPanel
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold

/**
 * The export screen (`claude/features/export.md`, *Export screen*): the choices of this export, then its progress, then
 * the finished file with the apps it can be sent to.
 *
 * @param securityName the displayed name of the page that turns file protection on
 */
@Composable
internal fun ExportScreen(
    navigation: SectionNavigation,
    state: ExportUiState,
    securityName: String,
    actions: ExportActions,
    share: ShareUiState,
    shareActions: ShareActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) {
    SectionScaffold(
        title = stringResource(R.string.common_action_export),
        navigation = navigation,
        modifier = modifier,
        snackbar = snackbar
    ) { padding ->
        val choices = state.choices
        if (choices == null && !state.isReadable) {
            Column(Modifier.padding(padding).padding(16.dp)) { SettingsUnreadable() }
            return@SectionScaffold
        }
        if (choices == null) {
            LoadingState(Modifier.padding(padding))
            return@SectionScaffold
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (val run = state.run) {
                is ExportState.Running -> Progress(run, actions.cancel)

                is ExportState.Ready -> {
                    ReadyFile(run.file.format.name, run.file.size, run.file.isEncrypted)
                    ShareSection(run.file.size, share, shareActions)
                }

                is ExportState.Failed, ExportState.Idle -> {
                    Choices(state, choices, securityName, actions)
                    if (run is ExportState.Failed) Failure(run.missingBytes)
                    Button(
                        onClick = actions.create,
                        enabled = state.canCreate,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        IllustratedIcon(Illustration.EXPORT, contentDescription = null, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_create))
                    }
                }
            }
        }
    }
    if (state.noticeOpen) PrivacyNotice(actions.confirmNotice, actions.dismissNotice)
}

@Composable
private fun Choices(state: ExportUiState, choices: ExportChoices, securityName: String, actions: ExportActions) {
    state.request?.let {
        Text(stringResource(R.string.export_count, it.count), style = MaterialTheme.typography.titleMedium)
    }
    Column(modifier = Modifier.selectableGroup()) {
        Text(
            stringResource(R.string.export_format_label),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() }
        )
        ExportFormat.entries.forEach { format ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = format == choices.format, role = Role.RadioButton) {
                        actions.onChange(choices.copy(format = format))
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = format == choices.format, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(format.label))
            }
        }
    }
    Column {
        if (state.request?.attachments != null) {
            SwitchRow(stringResource(R.string.export_include_photos), choices.includePhotos) {
                actions.onChange(choices.copy(includePhotos = it))
            }
        }
        if (state.request?.hasAudio == true) {
            SwitchRow(stringResource(R.string.export_include_audio), choices.includeAudio) {
                actions.onChange(choices.copy(includeAudio = it))
            }
        }
    }
    Column {
        Text(
            stringResource(if (state.encrypt) R.string.export_state_protected else R.string.export_state_unprotected),
            style = MaterialTheme.typography.bodyMedium
        )
        TextButton(onClick = actions.openSecurity) { Text(securityName) }
    }
    if (state.isBlocked) OperationRunning()
    if (!state.isReadable) SettingsUnreadable()
    if (state.encrypt) {
        PasswordEntry(choices.password, { actions.onChange(choices.copy(password = it)) }, actions.generatePassword)
    }
}

private val ExportFormat.label: Int
    get() = when (this) {
        ExportFormat.XLSX -> R.string.export_format_xlsx
        ExportFormat.CSV -> R.string.export_format_csv
        ExportFormat.TXT -> R.string.export_format_txt
    }

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The password is typed once: Show password lets the user check it, and it can be generated. */
@Composable
internal fun PasswordEntry(password: String, onChange: (String) -> Unit, onGenerate: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val tooShort = password.length < ExportPassword.MIN_LENGTH
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PasswordField(password, onChange, visible, onVisible = { visible = it }) {
            if (tooShort) {
                Text(stringResource(R.string.export_password_too_short, ExportPassword.MIN_LENGTH))
            } else {
                Text(stringResource(ExportPassword.strength(password).label))
            }
        }
        TextButton(
            onClick = {
                onGenerate()
                visible = true
            }
        ) { Text(stringResource(R.string.export_password_generate)) }
        Text(stringResource(R.string.export_password_guidance), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun PasswordField(
    password: String,
    onChange: (String) -> Unit,
    visible: Boolean,
    onVisible: (Boolean) -> Unit,
    isError: Boolean = false,
    supportingText: @Composable () -> Unit
) {
    OutlinedTextField(
        value = password,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.export_password_label)) },
        singleLine = true,
        isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        supportingText = supportingText,
        trailingIcon = {
            IconButton(onClick = { onVisible(!visible) }) {
                Icon(
                    painterResource(
                        if (visible) UiR.drawable.ic_action_visibility_off else UiR.drawable.ic_action_visibility
                    ),
                    stringResource(if (visible) R.string.export_password_hide else R.string.export_password_show)
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

private val PasswordStrength.label: Int
    get() = when (this) {
        PasswordStrength.WEAK -> R.string.export_password_weak
        PasswordStrength.MEDIUM -> R.string.export_password_medium
        PasswordStrength.STRONG -> R.string.export_password_strong
    }

@Composable
private fun Progress(run: ExportState.Running, onCancel: () -> Unit) = ProgressPanel(
    phase = stringResource(
        when (run.progress.phase) {
            ExportPhase.PREPARING -> R.string.export_phase_preparing
            ExportPhase.RECORDS -> R.string.export_phase_records
            ExportPhase.ATTACHMENTS -> R.string.export_phase_attachments
            ExportPhase.FINISHING -> R.string.export_phase_finishing
        }
    ),
    percent = run.progress.percent,
    count = ProgressCount(run.records, run.total),
    onCancel = onCancel.takeIf { run.progress.canCancel },
    cancelling = run.cancelling
)

/** @param missing the space to free first; `null` = another reason, which [text] says */
@Composable
internal fun Failure(missing: Long?, text: String = stringResource(R.string.export_failed)) {
    Text(
        if (missing == null) {
            text
        } else {
            stringResource(R.string.export_storage_full, fileSize(missing))
        },
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
    )
}

@Composable
internal fun ReadyFile(format: String, size: Long, isEncrypted: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.export_ready),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Text(stringResource(R.string.export_ready_details, format, fileSize(size)))
        if (isEncrypted) {
            Text(stringResource(R.string.export_password_guidance), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Why nothing can be started now (`claude/features/progress-feedback.md`, *Blocking operations*). */
@Composable
internal fun OperationRunning() = Text(
    stringResource(R.string.data_operation_running),
    style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
)

@Composable
internal fun fileSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** Before every unprotected export until the user turns it off (`claude/main/privacy-legal.md`, *In-app notices*). */
@Composable
private fun PrivacyNotice(onConfirm: (Boolean) -> Unit, onDismiss: () -> Unit) {
    var hide by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_notice_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.export_notice_body))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = hide, role = Role.Checkbox, onValueChange = { hide = it }),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = hide, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.export_notice_hide))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(hide) }) { Text(stringResource(R.string.export_create)) } },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        }
    )
}
