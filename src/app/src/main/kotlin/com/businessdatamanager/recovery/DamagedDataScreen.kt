package com.businessdatamanager.recovery

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import com.businessdatamanager.core.l10n.R

/**
 * Shown instead of the app when a database is damaged (`claude/main/robustness.md`, *Damaged databases*).
 *
 * @param onOpen opens the app with what can still be read; `null` = nothing can
 * @param onDelete "Delete all data", after its confirmation
 */
@Composable
fun DamagedDataScreen(onOpen: (() -> Unit)?, onDelete: () -> Unit, onCloseApp: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    MigrationPage {
        Text(stringResource(R.string.data_damaged))
        Text(stringResource(R.string.security_recovery_backup_hint))
        onOpen?.let {
            Button(onClick = it, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.common_action_ok))
            }
        }
        TextButton(onClick = onCloseApp, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.security_recovery_close_app))
        }
        TextButton(onClick = { asking = true }, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.data_delete_all), color = MaterialTheme.colorScheme.error)
        }
    }
    if (asking) {
        DeleteAllDialog(
            onConfirm = {
                asking = false
                onDelete()
            },
            onDismiss = { asking = false }
        )
    }
}

@Composable
private fun DeleteAllDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.data_delete_all)) },
    text = { Text(stringResource(R.string.data_delete_all_text)) },
    confirmButton = {
        TextButton(onClick = onConfirm) {
            Text(stringResource(R.string.common_action_delete), color = MaterialTheme.colorScheme.error)
        }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
)
