package com.businessdatamanager.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.ExpiredCount
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.BusyIndicator
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.security.rememberDeviceAuthentication
import java.text.NumberFormat

/**
 * The questions of the Data section and their answers.
 *
 * @param needsUnlock encryption is allowed, so "Delete all data" needs the device authentication
 */
@Composable
internal fun DataQuestions(
    viewModel: DataViewModel,
    needsUnlock: Boolean,
    openBackup: () -> Unit,
    onRestart: () -> Unit
) {
    val question by viewModel.question.collectAsState()
    val restart by viewModel.restart.collectAsState()
    val device = rememberDeviceAuthentication(stringResource(R.string.security_confirm_identity))
    LaunchedEffect(restart) { if (restart) onRestart() }
    DataQuestionDialog(
        question = question ?: return,
        onConfirm = {
            when (val asked = question) {
                is DataQuestion.Expire -> viewModel.confirmExpire()

                is DataQuestion.DeleteAll -> when {
                    !asked.again -> viewModel.askAgain()
                    needsUnlock -> device.unlockIfAvailable(viewModel::deleteAll)
                    else -> viewModel.deleteAll()
                }

                DataQuestion.Blocked, null -> viewModel.dismiss()
            }
        },
        onDismiss = viewModel::dismiss,
        onBackup = {
            viewModel.dismiss()
            openBackup()
        }
    )
}

@Composable
internal fun DataQuestionDialog(
    question: DataQuestion,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onBackup: () -> Unit
) = when (question) {
    DataQuestion.Blocked -> AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.data_operation_running)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_ok)) } }
    )

    is DataQuestion.Expire -> DeleteDialog(
        title = stringResource(R.string.data_retention_interval),
        canDelete = question.count != null && !question.running,
        canCancel = !question.running,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    ) {
        question.count?.takeUnless { question.running }?.let { Counts(it, question.changed.deleteExpiredTasks) }
            ?: BusyIndicator()
        if (question.failed) {
            Text(stringResource(R.string.security_recovery_failed), color = MaterialTheme.colorScheme.error)
        }
        Text(stringResource(R.string.security_recovery_dialog_body))
        Text(stringResource(R.string.data_retention_notice))
        TextButton(onClick = onBackup, enabled = !question.running) {
            Text(stringResource(R.string.data_backup_create))
        }
    }

    is DataQuestion.DeleteAll -> DeleteDialog(
        title = stringResource(R.string.data_delete_all),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    ) {
        val text = if (question.again) R.string.security_recovery_dialog_body else R.string.data_delete_all_text
        Text(stringResource(text))
    }
}

@Composable
private fun Counts(count: ExpiredCount, withTasks: Boolean) {
    val numbers = NumberFormat.getIntegerInstance(formattingLocale())
    Text(stringResource(R.string.data_retention_count, numbers.format(count.items)))
    if (withTasks) Text(stringResource(R.string.data_retention_count_tasks, numbers.format(count.tasks)))
}

@Composable
private fun DeleteDialog(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    canDelete: Boolean = true,
    canCancel: Boolean = true,
    content: @Composable () -> Unit
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { content() }
    },
    confirmButton = {
        TextButton(onClick = onConfirm, enabled = canDelete) { Text(stringResource(R.string.common_action_delete)) }
    },
    dismissButton = {
        TextButton(onClick = onDismiss, enabled = canCancel) { Text(stringResource(R.string.common_action_cancel)) }
    }
)
