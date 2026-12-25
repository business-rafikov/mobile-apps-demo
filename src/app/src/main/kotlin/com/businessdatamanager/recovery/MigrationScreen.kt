package com.businessdatamanager.recovery

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.storage.MigrationPhase
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.ui.component.ProgressPanel

/**
 * Shown instead of the app while the stored data is encrypted or decrypted (`claude/features/storage-encryption.md`,
 * *Enabling / disabling encryption*). The screen stays on, and Back does not leave it.
 */
@Composable
fun MigrationScreen(request: MigrationRequest, progress: OperationProgress<MigrationPhase>?, onCancel: () -> Unit) {
    var cancelling by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { }
    val starting = if (request.encrypt) MigrationPhase.ENCRYPTING else MigrationPhase.DECRYPTING
    val label = when (progress?.phase ?: starting) {
        MigrationPhase.ENCRYPTING -> R.string.security_encrypting
        MigrationPhase.DECRYPTING -> R.string.security_decrypting
        MigrationPhase.FINISHING -> R.string.security_finishing
    }
    MigrationPage {
        ProgressPanel(
            phase = stringResource(label),
            percent = progress?.percent,
            onCancel = {
                cancelling = true
                onCancel()
            }.takeIf { progress?.canCancel == true },
            cancelling = cancelling
        )
    }
}

/** @param missingBytes the space to free before the next attempt; `null` = another reason */
@Composable
fun MigrationFailedScreen(missingBytes: Long?, onContinue: () -> Unit) = MigrationPage {
    Text(stringResource(R.string.security_migration_failed))
    missingBytes?.let {
        val space = Formatter.formatShortFileSize(LocalContext.current, it)
        Text(stringResource(R.string.export_storage_full, space))
    }
    Button(onClick = onContinue, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.common_action_ok))
    }
}

@Composable
fun MigrationUnfinishedScreen(onCloseApp: () -> Unit) = MigrationPage {
    Text(stringResource(R.string.security_migration_unfinished))
    Button(onClick = onCloseApp, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.security_recovery_close_app))
    }
}

/** "Delete all data" could not delete everything. */
@Composable
fun WipeFailedScreen(onRetry: () -> Unit, onCloseApp: () -> Unit) = MigrationPage {
    Text(stringResource(R.string.security_recovery_failed))
    Button(onClick = onRetry, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.common_action_retry))
    }
    TextButton(onClick = onCloseApp, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.security_recovery_close_app))
    }
}

/** The keys of the encrypted data cannot be used now. */
@Composable
fun KeysUnavailableScreen(onRetry: () -> Unit, onCloseApp: () -> Unit) = MigrationPage {
    Text(stringResource(R.string.security_recovery_title))
    Button(onClick = onRetry, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.common_action_retry))
    }
    TextButton(onClick = onCloseApp, modifier = Modifier.align(Alignment.End)) {
        Text(stringResource(R.string.security_recovery_close_app))
    }
}

@Composable
internal fun MigrationPage(content: @Composable ColumnScope.() -> Unit) = Scaffold { padding ->
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        content = content
    )
}
