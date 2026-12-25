package com.businessdatamanager.feature.settings.about

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import com.businessdatamanager.core.l10n.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/** "Clear diagnostics log" (`claude/main/robustness.md`). */
@HiltViewModel
internal class AboutViewModel @Inject constructor(private val log: DiagnosticsLog) : ViewModel() {
    /** Only after the confirmation. */
    fun clearDiagnostics() {
        viewModelScope.launch { log.clear() }
    }
}

@Composable
internal fun ClearDiagnosticsDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.about_diagnostics_clear)) },
    text = { Text(stringResource(R.string.security_recovery_dialog_body)) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_action_delete)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
)
