package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.DateTimeException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** In the file of the settings, so "Delete all data" removes it with them. */
internal class DataStoreStorageHistory @Inject constructor(private val dataStore: DataStore<Preferences>) :
    StorageHistoryRepository {
    override val storageHistory: Flow<StorageHistory> = dataStore.preferencesOrNull()
        .map { read(it ?: emptyPreferences()) }
        .distinctUntilChanged()

    override suspend fun update(transform: (StorageHistory) -> StorageHistory) {
        dataStore.edit { prefs ->
            val history = transform(read(prefs))
            prefs[SAMPLES] = history.samples.joinToString("\n") {
                listOf(it.date.toEpochDay(), it.appBytes, it.totalBytes, it.freeBytes).joinToString(" ")
            }
            history.lastCheck?.let { prefs[LAST_CHECK] = it.toEpochDay().toString() } ?: prefs.remove(LAST_CHECK)
        }
    }

    private fun read(prefs: Preferences) = StorageHistory(
        samples = prefs[SAMPLES].orEmpty().lines().mapNotNull(::sample),
        lastCheck = prefs[LAST_CHECK]?.toLongOrNull()?.let(::day)
    )

    /** A damaged line is no sample. */
    private fun sample(line: String): StorageSample? {
        val parts = line.split(' ')
        val numbers = parts.mapNotNull(String::toLongOrNull)
        if (parts.size != FIELDS || numbers.size != FIELDS) return null
        val (day, app, total) = numbers
        return day(day)?.let { StorageSample(it, app, total, freeBytes = numbers.last()) }
    }

    private fun day(epochDay: Long): LocalDate? = try {
        LocalDate.ofEpochDay(epochDay)
    } catch (_: DateTimeException) {
        null
    }

    /** Stored key names and values are persisted: never rename them. */
    private companion object {
        const val FIELDS = 4

        /** One line per sample: epoch day, app bytes, total bytes, free bytes. */
        val SAMPLES = stringPreferencesKey("storage_samples")

        /** Epoch day. */
        val LAST_CHECK = stringPreferencesKey("storage_last_check")
    }
}
