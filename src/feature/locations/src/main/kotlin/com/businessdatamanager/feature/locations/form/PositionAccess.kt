package com.businessdatamanager.feature.locations.form

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.openSystemSettings
import com.businessdatamanager.feature.locations.position.PositionReader
import com.businessdatamanager.feature.locations.position.PositionSource

/** Opens the choice between a precise and an approximate position; [Dialogs] shows it and what follows. */
internal class PositionAccess(val ask: () -> Unit, private val dialogs: @Composable () -> Unit) {
    @Composable
    fun Dialogs() = dialogs()
}

private enum class PositionDialog { CHOICE, LOCATION_OFF, ACCESS_OFF }

/**
 * Taking the position (`claude/main/permissions.md`, *Runtime requests*): the explanation with the choice, Android's
 * question when access is missing, then the measurement. Precise falls back to approximate access when only that was
 * allowed. The measurement ends when the form is no longer visible.
 */
@Composable
internal fun rememberPositionAccess(source: PositionSource, reader: PositionReader): PositionAccess {
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf<PositionDialog?>(null) }
    var precise by rememberSaveable { mutableStateOf(true) }
    val start = { if (source.isOn) reader.start(precise) else dialog = PositionDialog.LOCATION_OFF }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val askAgain = context.findActivity()
            ?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (source.isAllowed(precise = false)) {
            start()
        } else if (askAgain == false) {
            dialog = PositionDialog.ACCESS_OFF
        }
    }
    FinishWhenLeft(reader)
    return PositionAccess(ask = { dialog = PositionDialog.CHOICE }) {
        when (dialog) {
            PositionDialog.CHOICE -> PositionChoiceDialog(
                precise = precise,
                onChange = { precise = it },
                onConfirm = {
                    dialog = null
                    if (source.isAllowed(precise)) start() else request.launch(permissions(precise))
                },
                onDismiss = { dialog = null }
            )

            PositionDialog.LOCATION_OFF -> SettingsDialog(R.string.locations_off, { dialog = null }) {
                context.openSystemSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }

            PositionDialog.ACCESS_OFF -> SettingsDialog(R.string.locations_permission_off, { dialog = null }) {
                val app = Uri.fromParts("package", context.packageName, null)
                context.openSystemSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
            }

            null -> Unit
        }
    }
}

/** Android 12 and later let the user answer the precise question with approximate access. */
private fun permissions(precise: Boolean): Array<String> = listOfNotNull(
    Manifest.permission.ACCESS_FINE_LOCATION.takeIf { precise },
    Manifest.permission.ACCESS_COARSE_LOCATION
).toTypedArray()

@Composable
internal fun PositionChoiceDialog(
    precise: Boolean,
    onChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.locations_coordinates_get)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.locations_coordinates_explanation))
            Column(modifier = Modifier.selectableGroup()) {
                Choice(R.string.locations_precise, precise) { onChange(true) }
                Choice(R.string.locations_approximate, !precise) { onChange(false) }
            }
        }
    },
    confirmButton = {
        TextButton(onClick = onConfirm) { Text(stringResource(R.string.capture_microphone_continue)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
)

@Composable
private fun Choice(label: Int, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label))
    }
}

@Composable
private fun SettingsDialog(text: Int, onClose: () -> Unit, onOpen: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    text = { Text(stringResource(text)) },
    confirmButton = {
        TextButton(
            onClick = {
                onClose()
                onOpen()
            }
        ) { Text(stringResource(R.string.capture_microphone_settings)) }
    },
    dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_action_cancel)) } }
)

@Composable
private fun FinishWhenLeft(reader: PositionReader) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, reader) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) reader.finish() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
