package com.businessdatamanager.feature.capture

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.forms.PictureLaunchers
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldType

/** Before reading a code into [scanField]: the limitations note, then the camera or the photo picker. */
@Composable
internal fun ScanDialog(
    viewModel: CaptureViewModel,
    scanField: String?,
    pictures: PictureLaunchers,
    onClose: () -> Unit
) {
    scanField?.let { id -> viewModel.fields.firstOrNull { it.id.value == id } }?.let { field ->
        ScanSourceDialog(
            isQr = field.type == FieldType.QR,
            onTakePicture = {
                onClose()
                pictures.takeScanPicture(field.id)
            },
            onChoosePicture = {
                onClose()
                pictures.chooseScanPicture(field.id)
            },
            onDismiss = { onClose() }
        )
    }
}

/**
 * Before reading a code: the limitations note of the on-device reader (`claude/features/scanned-codes.md`, *Capture
 * and decoding*), then the camera or the photo picker.
 */
@Composable
private fun ScanSourceDialog(
    isQr: Boolean,
    onTakePicture: () -> Unit,
    onChoosePicture: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isQr) R.string.capture_qr_tips_title else R.string.capture_barcode_tips_title))
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (isQr) R.string.capture_qr_tips_body else R.string.capture_barcode_tips_body))
            }
        },
        confirmButton = {
            Column {
                TextButton(onClick = onTakePicture) { Text(stringResource(R.string.capture_scan_take_picture)) }
                TextButton(onClick = onChoosePicture) { Text(stringResource(R.string.capture_scan_choose_picture)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}
