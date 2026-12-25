package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import java.time.Period
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class DataStoreDataSettings @Inject constructor(private val dataStore: DataStore<Preferences>) :
    DataSettingsRepository {

    // As in DataStoreSettingsRepository: an unreadable file means the defaults, never a crash.
    override val dataSettings: Flow<DataSettings> = dataStore.preferencesOrNull()
        .map { read(it ?: emptyPreferences()) }
        .distinctUntilChanged()

    override suspend fun update(transform: (DataSettings) -> DataSettings) {
        dataStore.edit { prefs -> write(prefs, transform(read(prefs))) }
    }

    override suspend fun resetAll() {
        dataStore.edit { it.clear() }
    }

    private fun read(prefs: Preferences) = DataSettings(
        keepRecords = prefs[Keys.KEEP]?.let(::period),
        cleanupInterval = CleanupInterval.entries.firstOrNull { it.name == prefs[Keys.INTERVAL] }
            ?: CleanupInterval.WEEKLY,
        deleteExpiredTasks = prefs[Keys.TASKS] == true,
        backupReminder = BackupReminder.entries.firstOrNull { it.name == prefs[Keys.REMINDER] }
            ?: BackupReminder.MONTH,
        lastCleanup = prefs[Keys.LAST_CLEANUP]?.let(Instant::ofEpochMilli),
        remindFrom = prefs[Keys.REMIND_FROM]?.let(Instant::ofEpochMilli)
    )

    /** A value that is no positive period keeps the records: nothing is ever deleted because of a damaged setting. */
    private fun period(stored: String): Period? = try {
        Period.parse(stored).takeIf { !it.isNegative && !it.isZero }
    } catch (_: DateTimeParseException) {
        null
    }

    private fun write(prefs: MutablePreferences, settings: DataSettings) {
        prefs.put(Keys.KEEP, settings.keepRecords?.toString())
        prefs[Keys.INTERVAL] = settings.cleanupInterval.name
        prefs[Keys.TASKS] = settings.deleteExpiredTasks
        prefs[Keys.REMINDER] = settings.backupReminder.name
        prefs.put(Keys.LAST_CLEANUP, settings.lastCleanup?.toEpochMilli())
        prefs.put(Keys.REMIND_FROM, settings.remindFrom?.toEpochMilli())
    }

    private fun <T : Any> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }

    /** Stored key names and values are persisted: never rename them. */
    private object Keys {
        /** ISO 8601 period, e.g. `P30D`; absent = forever. */
        val KEEP = stringPreferencesKey("keep_records")
        val INTERVAL = stringPreferencesKey("cleanup_interval")
        val TASKS = booleanPreferencesKey("delete_expired_tasks")
        val REMINDER = stringPreferencesKey("backup_reminder")

        /** Epoch milliseconds, as is the next one. */
        val LAST_CLEANUP = longPreferencesKey("last_cleanup")
        val REMIND_FROM = longPreferencesKey("backup_remind_from")
    }
}
