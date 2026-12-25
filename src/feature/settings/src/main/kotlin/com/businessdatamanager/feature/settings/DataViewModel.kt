package com.businessdatamanager.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.ExpiredCount
import com.businessdatamanager.core.data.recovery.StoredDataWipe
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.settings.BackupReminder
import com.businessdatamanager.core.settings.CleanupInterval
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.settings.DataSettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import java.time.Period
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Data section asks before it deletes something. */
internal sealed interface DataQuestion {
    /** Another long operation runs, so nothing can be deleted now. */
    data object Blocked : DataQuestion

    /**
     * Records expire at once with the [changed] settings.
     *
     * @property count `null` while they are counted
     * @property running they are being deleted
     * @property failed the last attempt deleted not all of them
     */
    data class Expire(
        val changed: DataSettings,
        val count: ExpiredCount? = null,
        val running: Boolean = false,
        val failed: Boolean = false
    ) : DataQuestion

    /** "Delete all data". @property again the second confirmation */
    data class DeleteAll(val again: Boolean = false) : DataQuestion
}

/** Records the confirmed "Delete all data" ([StoredDataWipe.request]). */
internal fun interface WipeRequest {
    suspend fun request()
}

@Module
@InstallIn(SingletonComponent::class)
internal object WipeRequestModule {
    @Provides
    fun provideWipeRequest(wipe: StoredDataWipe) = WipeRequest(wipe::request)
}

/** The Data section of the Settings page (`claude/data/data-lifecycle.md`). */
@HiltViewModel
internal class DataViewModel @Inject constructor(
    private val settings: DataSettingsRepository,
    private val cleanup: DataCleanup,
    private val wipe: WipeRequest,
    private val operations: LongOperations,
    diagnostics: Diagnostics
) : ViewModel() {
    private val writes = SettingWrites(diagnostics)

    /** Messages about settings that could not be saved. */
    val messages: Flow<Int> = writes.messages

    val state: StateFlow<DataSettings> =
        settings.dataSettings.stateIn(viewModelScope, SharingStarted.Eagerly, DataSettings())

    private val mutableQuestion = MutableStateFlow<DataQuestion?>(null)
    val question: StateFlow<DataQuestion?> = mutableQuestion.asStateFlow()

    private val mutableRestart = MutableStateFlow(false)

    /** The app must be started again: all data is deleted before anything opens it. */
    val restart: StateFlow<Boolean> = mutableRestart.asStateFlow()

    /** @param period `null` = forever */
    fun setKeepRecords(period: Period?) = change { it.copy(keepRecords = period) }

    fun setDeleteExpiredTasks(delete: Boolean) = change { it.copy(deleteExpiredTasks = delete) }

    fun setCleanupInterval(value: CleanupInterval) = store { it.copy(cleanupInterval = value) }

    fun setBackupReminder(value: BackupReminder) = store { it.copy(backupReminder = value) }

    fun askDeleteAll() {
        mutableQuestion.value = if (isBlocked) DataQuestion.Blocked else DataQuestion.DeleteAll()
    }

    /** The first confirmation of "Delete all data". */
    fun askAgain() {
        if (question.value is DataQuestion.DeleteAll) mutableQuestion.value = DataQuestion.DeleteAll(again = true)
    }

    /** Only after both confirmations and the device authentication. */
    fun deleteAll() {
        if (isBlocked) {
            mutableQuestion.value = DataQuestion.Blocked
            return
        }
        mutableQuestion.value = null
        viewModelScope.launch {
            if (writes.run(wipe::request)) mutableRestart.value = true
        }
    }

    fun dismiss() {
        if ((question.value as? DataQuestion.Expire)?.running != true) mutableQuestion.value = null
    }

    /** Stores the changed settings and deletes what expires with them. */
    fun confirmExpire() {
        val asked = question.value as? DataQuestion.Expire ?: return
        if (asked.running || asked.count == null) return
        mutableQuestion.value = asked.copy(running = true, failed = false)
        viewModelScope.launch {
            val isStored = writes.run {
                settings.update {
                    it.copy(
                        keepRecords = asked.changed.keepRecords,
                        deleteExpiredTasks = asked.changed.deleteExpiredTasks
                    )
                }
            }
            mutableQuestion.value = if (isStored && cleanup.run()) null else asked.copy(failed = true)
        }
    }

    /** Asks first when more records expire than before. */
    private fun change(transform: (DataSettings) -> DataSettings) {
        viewModelScope.launch {
            val current = settings.dataSettings.first()
            val changed = transform(current)
            when {
                !cleanup.expiresMore(current, changed) -> writes.run { settings.update(transform) }

                isBlocked -> mutableQuestion.value = DataQuestion.Blocked

                else -> {
                    val asked = DataQuestion.Expire(changed)
                    mutableQuestion.value = asked
                    val isCounted = writes.run {
                        val count = cleanup.count(changed)
                        mutableQuestion.compareAndSet(asked, asked.copy(count = count))
                    }
                    if (!isCounted) mutableQuestion.compareAndSet(asked, null)
                }
            }
        }
    }

    private fun store(transform: (DataSettings) -> DataSettings) {
        viewModelScope.launch { writes.run { settings.update(transform) } }
    }

    private val isBlocked: Boolean get() = operations.running.value != null
}

private fun DataCleanup.expiresMore(current: DataSettings, changed: DataSettings): Boolean {
    val after = cutoff(changed) ?: return false
    val before = cutoff(current)
    return before == null || after > before || (changed.deleteExpiredTasks && !current.deleteExpiredTasks)
}
