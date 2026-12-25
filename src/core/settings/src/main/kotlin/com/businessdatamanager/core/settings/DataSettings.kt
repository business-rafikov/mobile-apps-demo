package com.businessdatamanager.core.settings

import java.time.Instant
import java.time.Period
import kotlinx.coroutines.flow.Flow

/** Settings → Data → "Delete expired records": how often the cleanup runs. */
enum class CleanupInterval(val days: Long) {
    DAILY(days = 1),
    WEEKLY(days = 7),
    BIWEEKLY(days = 14),
    MONTHLY(days = 30)
}

/** Settings → Data → "Backup reminder". @property days without a backup until the reminder; `null` = no reminder */
enum class BackupReminder(val days: Long?) {
    OFF(days = null),
    WEEK(days = 7),
    MONTH(days = 30),
    QUARTER(days = 90)
}

/**
 * The Data section of claude/features/settings.md, with what its functions remember.
 *
 * @property keepRecords "Keep records for"; `null` = forever
 * @property lastCleanup the last complete cleanup
 * @property remindFrom the backup reminder counts from here: the last backup or closed reminder, or the first start
 */
data class DataSettings(
    val keepRecords: Period? = null,
    val cleanupInterval: CleanupInterval = CleanupInterval.WEEKLY,
    val deleteExpiredTasks: Boolean = false,
    val backupReminder: BackupReminder = BackupReminder.MONTH,
    val lastCleanup: Instant? = null,
    val remindFrom: Instant? = null
)

interface DataSettingsRepository {
    val dataSettings: Flow<DataSettings>

    suspend fun update(transform: (DataSettings) -> DataSettings)

    /** Every setting of the app returns to its default ("Delete all data", claude/data/data-lifecycle.md). */
    suspend fun resetAll()
}
