package com.businessdatamanager.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.openSystemSettings
import com.businessdatamanager.core.ui.security.AllowEncryptionDialog
import com.businessdatamanager.core.ui.security.DeviceAuthentication
import com.businessdatamanager.core.ui.security.rememberDeviceAuthentication

/** A change of a Security setting that the user confirms first. */
internal enum class SecurityChange { ALLOW, DISALLOW, ENCRYPT, DECRYPT }

/**
 * The confirmations and the device authentication of the Security settings (`claude/features/storage-encryption.md`).
 *
 * @param onRestart starts the app again
 */
@Composable
internal fun securityActions(viewModel: SettingsViewModel, onRestart: () -> Unit): SecurityActions {
    var change by rememberSaveable { mutableStateOf<SecurityChange?>(null) }
    val context = LocalContext.current
    val device = rememberDeviceAuthentication(stringResource(R.string.security_confirm_identity))
    val state by viewModel.state.collectAsState()
    val restart by viewModel.restart.collectAsState()
    LaunchedEffect(restart) { if (restart) onRestart() }
    LifecycleStartEffect(viewModel) {
        viewModel.setHasScreenLock(DeviceAuthentication.isAvailable(context))
        onStopOrDispose { }
    }
    change?.let { asked ->
        SecurityDialog(
            change = asked,
            // Without encrypted stored data there is nothing to decrypt.
            restarts = asked != SecurityChange.DISALLOW || state?.security?.settings?.encryptStoredData == true,
            onConfirm = {
                change = null
                when (asked) {
                    SecurityChange.ALLOW -> viewModel.allowEncryption()
                    SecurityChange.DISALLOW -> device.unlockIfAvailable { viewModel.disallowEncryption() }
                    SecurityChange.ENCRYPT -> viewModel.encryptStoredData(true)
                    SecurityChange.DECRYPT -> device.unlockIfAvailable { viewModel.encryptStoredData(false) }
                }
            },
            onDismiss = { change = null }
        )
    }
    return SecurityActions(
        allowEncryption = { change = if (it) SecurityChange.ALLOW else SecurityChange.DISALLOW },
        encryptStoredData = { change = if (it) SecurityChange.ENCRYPT else SecurityChange.DECRYPT },
        encryptBackups = viewModel::setEncryptBackups,
        rememberPassword = viewModel::setRememberPassword,
        forgetPassword = viewModel::forgetPassword,
        appLock = { value -> device.unlock { viewModel.setAppLock(value) } },
        autoLock = viewModel::setAutoLock,
        openScreenLockSettings = { context.openSystemSettings(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
    )
}

/** @param restarts the change needs a restart of the app, because stored data is encrypted or decrypted */
@Composable
internal fun SecurityDialog(change: SecurityChange, restarts: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    if (change == SecurityChange.ALLOW) {
        AllowEncryptionDialog(onConfirm, onDismiss)
        return
    }
    val title = if (change == SecurityChange.ENCRYPT) R.string.security_stored else R.string.security_disallow_title
    val consequence = when (change) {
        SecurityChange.DISALLOW -> R.string.security_disallow_body
        SecurityChange.DECRYPT -> R.string.security_decrypt_body
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                consequence?.let { Text(stringResource(it)) }
                if (restarts) Text(stringResource(R.string.security_restart_body))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}
