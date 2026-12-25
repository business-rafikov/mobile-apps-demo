package com.businessdatamanager.feature.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.BusyButton

/**
 * Confirms deleting an item (`claude/features/records.md`, *Delete*): what goes with it, then Delete, which shows the
 * busy indicator while the delete runs.
 */
@Composable
internal fun DeleteItemDialog(deletion: DeletionState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!deletion.deleting) onDismiss() },
        title = { Text(stringResource(R.string.records_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.records_delete_body))
                if (deletion.photos > 0) {
                    Text(stringResource(R.string.records_delete_photos, deletion.photos))
                }
                if (deletion.clips > 0) {
                    Text(stringResource(R.string.records_delete_clips, deletion.clips))
                }
            }
        },
        confirmButton = {
            BusyButton(
                text = stringResource(R.string.common_action_delete),
                busy = deletion.deleting,
                onClick = onConfirm
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deletion.deleting) {
                Text(stringResource(R.string.common_action_cancel))
            }
        }
    )
}
