package com.businessdatamanager.feature.settings

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.BackupReminder
import com.businessdatamanager.core.settings.CleanupInterval
import com.businessdatamanager.core.settings.DataSettings
import java.time.Period
import java.util.Locale

/** The Data section: retention, backup, search and "Delete all data" (`claude/data/data-lifecycle.md`). */
internal class DataEntries(
    private val context: Context,
    private val locale: Locale,
    private val state: SettingsState,
    private val actions: SettingsActions
) {
    private val data: DataSettings = state.data

    fun group() = SettingGroup(
        text(R.string.settings_section_data),
        retention() + backup() + listOf(
            SettingEntry.Toggle(
                text(R.string.settings_search_accents),
                state.general.foldDiacritics,
                onChange = actions.setFoldDiacritics
            ),
            SettingEntry.Action(text(R.string.sharing_history_title), actions.data.openHistory),
            SettingEntry.Action(text(R.string.data_delete_all), actions.data.deleteAll)
        ),
        isData = true
    )

    private fun retention(): List<SettingEntry> {
        val intervals = CleanupInterval.entries.map { value ->
            Option(text(value.label), value == data.cleanupInterval) { actions.data.cleanupInterval(value) }
        }
        return listOf(
            SettingEntry.Value(
                text(R.string.data_retention_keep),
                label(data.keepRecords),
                SettingEditor.KeepRecords(
                    options = KEEP.map { value ->
                        Option(label(value), value == data.keepRecords) { actions.data.keepRecords(value) }
                    },
                    customDays = data.keepRecords?.takeIf { it !in KEEP }?.days,
                    onCustomDays = { actions.data.keepRecords(Period.ofDays(it)) }
                )
            ),
            SettingEntry.Value(
                text(R.string.data_retention_interval),
                text(data.cleanupInterval.label),
                SettingEditor.Options(intervals)
            ),
            SettingEntry.Toggle(
                text(R.string.data_retention_tasks),
                data.deleteExpiredTasks,
                onChange = actions.data.deleteExpiredTasks
            )
        )
    }

    private fun backup(): List<SettingEntry> {
        val reminders = BackupReminder.entries.map { value ->
            Option(label(value), value == data.backupReminder) { actions.data.backupReminder(value) }
        }
        return listOf(
            SettingEntry.Action(text(R.string.data_backup_create), actions.data.openBackup),
            SettingEntry.Action(text(R.string.data_restore), actions.data.openRestore),
            SettingEntry.Value(
                text(R.string.data_reminder),
                label(data.backupReminder),
                SettingEditor.Options(reminders)
            )
        )
    }

    private fun label(period: Period?): String = when {
        period == null -> text(R.string.data_retention_forever)
        period.years > 0 -> measure(period.years.toLong(), MeasureUnit.YEAR)
        else -> measure(period.days.toLong(), MeasureUnit.DAY)
    }

    private fun label(reminder: BackupReminder): String =
        reminder.days?.let { measure(it, MeasureUnit.DAY) } ?: text(R.string.data_reminder_off)

    private fun measure(count: Long, unit: MeasureUnit): String =
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).format(Measure(count, unit))

    private fun text(id: Int) = context.getString(id)

    private companion object {
        val KEEP = listOf(null) + listOf(30, 90).map(Period::ofDays) + listOf(1, 2, 5, 10).map(Period::ofYears)
    }
}

private val CleanupInterval.label: Int
    get() = when (this) {
        CleanupInterval.DAILY -> R.string.data_interval_daily
        CleanupInterval.WEEKLY -> R.string.data_interval_weekly
        CleanupInterval.BIWEEKLY -> R.string.data_interval_biweekly
        CleanupInterval.MONTHLY -> R.string.data_interval_monthly
    }
