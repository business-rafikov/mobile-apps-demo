package com.businessdatamanager.core.ui.security

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import com.businessdatamanager.core.l10n.R

/**
 * The confirmation dialog of "Allow encryption" (claude/features/storage-encryption.md, *Allow encryption*). Never
 * skipped; it refers to the warning shown above the control that opened it. **Turn on** is enabled only while the
 * checkbox is ticked; dismissing it changes nothing.
 */
@Composable
fun AllowEncryptionDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var understood by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.security_allow_dialog_title)) },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = understood, role = Role.Checkbox, onValueChange = { understood = it }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = understood, onCheckedChange = null)
                Text(stringResource(R.string.security_allow_dialog_checkbox))
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = understood) {
                Text(stringResource(R.string.security_allow_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.security_allow_dialog_cancel)) }
        }
    )
}
