package com.businessdatamanager.recovery

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.recovery.RecoveryStatus
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.BusyCircle

/**
 * Shown instead of the app when encrypted data can no longer be decrypted (`claude/features/storage-encryption.md`,
 * *Encrypted-data cleanup*): explains what will be deleted, requires a checkbox and a second confirmation, then runs
 * the cleanup. "Close app" leaves everything untouched.
 *
 * @param onCleanUp `true` = the user wants to restore a backup afterwards
 * @param onRetry checks the keys again; offered only while they are not known to be lost
 */
@Composable
fun KeyRecoveryScreen(
    status: RecoveryStatus,
    phase: RecoveryPhase,
    onCleanUp: (thenRestore: Boolean) -> Unit,
    onRetry: () -> Unit,
    onCloseApp: () -> Unit
) {
    var understood by rememberSaveable { mutableStateOf(false) }
    // Which of the two buttons waits for the second confirmation.
    var thenRestore by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val busy = phase == RecoveryPhase.CLEANING_UP

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Explanation(status)
            if (status.keyState == KeyState.UNAVAILABLE) {
                Button(onClick = onRetry, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.common_action_retry))
                }
            }
            UnderstoodCheckbox(checked = understood, enabled = !busy) { understood = it }
            if (phase == RecoveryPhase.FAILED) {
                Text(stringResource(R.string.security_recovery_failed), color = MaterialTheme.colorScheme.error)
            }
            if (busy) Progress()
            Actions(
                deleteEnabled = understood && !busy,
                closeEnabled = !busy,
                // Without deleted records there is nothing to restore.
                offersRestore = status.deletesStoredData,
                onDelete = { thenRestore = it },
                onCloseApp = onCloseApp
            )
        }
    }

    thenRestore?.let { restore ->
        ConfirmDialog(
            onConfirm = {
                thenRestore = null
                onCleanUp(restore)
            },
            onDismiss = { thenRestore = null }
        )
    }
}

/** What happened and exactly what the cleanup deletes. */
@Composable
private fun Explanation(status: RecoveryStatus) {
    Text(stringResource(R.string.security_recovery_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.security_recovery_reason))
    Text(
        stringResource(
            if (status.deletesStoredData) {
                R.string.security_recovery_deletes_data
            } else {
                R.string.security_recovery_deletes_secrets
            }
        )
    )
    if (status.deletesStoredData) Text(stringResource(R.string.security_recovery_backup_hint))
}

@Composable
private fun Actions(
    deleteEnabled: Boolean,
    closeEnabled: Boolean,
    offersRestore: Boolean,
    onDelete: (thenRestore: Boolean) -> Unit,
    onCloseApp: () -> Unit
) {
    if (offersRestore) {
        DeleteButton(R.string.security_recovery_restore, deleteEnabled, onClick = { onDelete(true) })
    }
    DeleteButton(R.string.security_recovery_delete, deleteEnabled, onClick = { onDelete(false) })
    OutlinedButton(onClick = onCloseApp, enabled = closeEnabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.security_recovery_close_app))
    }
}

@Composable
private fun DeleteButton(@StringRes text: Int, enabled: Boolean, onClick: () -> Unit) = Button(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError
    ),
    modifier = Modifier.fillMaxWidth()
) { Text(stringResource(text)) }

@Composable
private fun UnderstoodCheckbox(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(stringResource(R.string.security_recovery_confirm_checkbox), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Progress() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BusyCircle()
        Text(stringResource(R.string.security_recovery_progress))
    }
}

/** The second confirmation (`claude/features/storage-encryption.md`, *Encrypted-data cleanup*). */
@Composable
private fun ConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.security_recovery_dialog_title)) },
        text = { Text(stringResource(R.string.security_recovery_dialog_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.security_recovery_dialog_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.security_recovery_dialog_cancel)) }
        }
    )
}
