package com.businessdatamanager.feature.export.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.data.SharingLogStore
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.DataSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** When the last backup was sent or saved; `null` = never. */
internal fun interface LastBackup {
    suspend fun time(): Instant?
}

/**
 * Reminds of a backup when none was made for the chosen time (`claude/data/data-lifecycle.md`, *Backup & restore*). The
 * time counts from the last backup, the last closed reminder or the first start of the app.
 */
@HiltViewModel
internal class BackupReminderViewModel(
    private val settings: DataSettingsRepository,
    private val lastBackup: LastBackup,
    private val clock: Clock,
    private val diagnostics: Diagnostics
) : ViewModel() {
    @Inject
    constructor(settings: DataSettingsRepository, log: SharingLogStore, diagnostics: Diagnostics) : this(
        settings,
        LastBackup { log.all().filter { it.itemKind == SharedItemKind.BACKUP }.maxOfOrNull { it.sharedAt } },
        Clock.systemUTC(),
        diagnostics
    )

    private val mutableIsDue = MutableStateFlow(false)
    val isDue: StateFlow<Boolean> = mutableIsDue.asStateFlow()

    /** Whenever the main page becomes visible. */
    fun check() {
        viewModelScope.launch {
            // Without the log, nothing is shown this time.
            diagnostics.attempt("backup.reminder.check_failed", CONTEXT) {
                val current = settings.dataSettings.first()
                val now = clock.instant()
                val backup = lastBackup.time()
                // Kept beside the log, whose entries can expire before the reminder is due.
                val from = listOfNotNull(current.remindFrom, backup).maxOrNull() ?: now
                if (from != current.remindFrom) store(from)
                mutableIsDue.value = current.backupReminder.days?.let { from + Duration.ofDays(it) <= now } ?: false
            }
        }
    }

    fun close() {
        mutableIsDue.value = false
        viewModelScope.launch { store(clock.instant()) }
    }

    /** When this fails, the reminder only comes earlier. */
    private suspend fun store(from: Instant) {
        diagnostics.attempt("backup.reminder.save_failed", CONTEXT) {
            settings.update { it.copy(remindFrom = from) }
        }
    }

    private companion object {
        const val CONTEXT = "backup.reminder"
    }
}

/** The reminder on the main page; nothing while no backup is due. */
@Composable
fun BackupReminderBanner(onCreateBackup: () -> Unit) = BackupReminderBanner(hiltViewModel(), onCreateBackup)

@Composable
private fun BackupReminderBanner(viewModel: BackupReminderViewModel, onCreateBackup: () -> Unit) {
    val isDue by viewModel.isDue.collectAsState()
    LifecycleStartEffect(viewModel) {
        viewModel.check()
        onStopOrDispose { }
    }
    if (isDue) BackupReminderCard(onCreateBackup, onClose = viewModel::close)
}

@Composable
internal fun BackupReminderCard(onCreateBackup: () -> Unit, onClose: () -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp)) {
        Text(stringResource(R.string.data_reminder_text), Modifier.padding(end = 8.dp))
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onClose) { Text(stringResource(R.string.onboarding_encryption_not_now)) }
            TextButton(onClick = onCreateBackup) { Text(stringResource(R.string.data_backup_create)) }
        }
    }
}
