package com.businessdatamanager.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.locale.formattingLocale
import java.text.NumberFormat

/**
 * The progress of a long operation (`claude/features/progress-feedback.md`, *Progress bar*): the phase, the bar with
 * its percentage, the count and Cancel, which asks first.
 *
 * @param phase the localized phase label; TalkBack announces each change
 * @param percent `null` while the work is still being counted (indeterminate bar)
 * @param onCancel `null` when cancelling is no longer possible
 * @param cancelling the operation is being cleaned up after a cancel
 */
@Composable
fun ProgressPanel(
    phase: String,
    percent: Int?,
    modifier: Modifier = Modifier,
    count: ProgressCount? = null,
    onCancel: (() -> Unit)? = null,
    cancelling: Boolean = false
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val locale = formattingLocale()
    val label = if (cancelling) stringResource(R.string.common_progress_cancelling) else phase
    val shownPercent = percent.takeUnless { cancelling }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        val bar = Modifier.fillMaxWidth().semantics { contentDescription = label }
        if (shownPercent == null) {
            BusyBar(modifier = bar)
        } else {
            LinearProgressIndicator(progress = { shownPercent / FULL }, modifier = bar)
            Row(modifier = Modifier.fillMaxWidth()) {
                val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
                count?.let {
                    val text = stringResource(
                        R.string.common_progress_count,
                        numbers.format(it.done),
                        numbers.format(it.total)
                    )
                    Text(
                        LEFT_TO_RIGHT + text + END_OF_DIRECTION,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    remember(locale) { NumberFormat.getPercentInstance(locale) }.format(shownPercent / FULL),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (onCancel != null || cancelling) {
            OutlinedButton(
                onClick = { confirming = true },
                enabled = !cancelling,
                modifier = Modifier.align(Alignment.End)
            ) { Text(stringResource(R.string.common_action_cancel)) }
        }
    }
    if (confirming && !cancelling && onCancel != null) {
        CancelDialog(
            onStop = {
                confirming = false
                onCancel()
            },
            onKeep = { confirming = false }
        )
    }
}

@Composable
private fun CancelDialog(onStop: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.common_progress_cancel_title)) },
        text = { Text(stringResource(R.string.common_progress_cancel_body)) },
        confirmButton = {
            TextButton(onClick = onStop) { Text(stringResource(R.string.common_progress_cancel_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onKeep) { Text(stringResource(R.string.common_progress_cancel_keep)) }
        }
    )
}

private const val FULL = 100f

/** Without these isolates a right-to-left layout shows the total before the finished records. */
private const val LEFT_TO_RIGHT = "\u2066"
private const val END_OF_DIRECTION = "\u2069"
