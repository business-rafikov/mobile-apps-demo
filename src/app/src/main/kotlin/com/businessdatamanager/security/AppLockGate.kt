package com.businessdatamanager.security

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.security.DeviceAuthentication
import com.businessdatamanager.core.ui.security.rememberDeviceAuthentication

/**
 * Shows [content] while the app is unlocked (`claude/features/storage-encryption.md`, *App lock*). While it is locked,
 * the content is not only covered but gone, with its open dialogs; it comes back as after a rotation.
 */
@Composable
fun AppLockGate(
    state: AppLockState,
    onUnlocked: () -> Unit,
    onNoticeShown: () -> Unit,
    onResetConfirmed: () -> Unit,
    content: @Composable () -> Unit
) {
    val contentState = rememberSaveableStateHolder()
    when {
        state.settings == null -> Unit
        state.locked -> LockedApp(onUnlocked)
        else -> contentState.SaveableStateProvider("app") { content() }
    }
    when {
        state.lockRemoved -> Notice(R.string.security_lock_removed, onNoticeShown)
        state.settings?.wereReset == true && !state.locked -> Notice(R.string.errors_settings_reset, onResetConfirmed)
    }
}

@Composable
private fun Notice(@StringRes text: Int, onRead: () -> Unit) = AlertDialog(
    onDismissRequest = onRead,
    text = { Text(stringResource(text)) },
    confirmButton = { TextButton(onClick = onRead) { Text(stringResource(R.string.common_action_ok)) } }
)

/** Opens the system's unlock window whenever the app comes to the front; the button opens it again. */
@Composable
private fun LockedApp(onUnlocked: () -> Unit) {
    val device = rememberDeviceAuthentication(stringResource(R.string.security_unlock)) { onUnlocked() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, device) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Coming back from an unlock window that was an activity: its result is still on the way.
            if (!DeviceAuthentication.isOpen) device.unlock()
        }
    }
    LockScreen(onUnlock = { device.unlock() })
}

@Composable
internal fun LockScreen(onUnlock: () -> Unit) = Scaffold { padding ->
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.security_locked),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Button(onClick = onUnlock) { Text(stringResource(R.string.security_unlock)) }
    }
}
