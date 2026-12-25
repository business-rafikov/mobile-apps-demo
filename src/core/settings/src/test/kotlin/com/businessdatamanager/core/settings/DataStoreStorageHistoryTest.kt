package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreStorageHistoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun keepsTheSamplesAndIgnoresDamagedLines() = runBlocking {
        val store = PreferenceDataStoreFactory.create {
            folder.root.resolve("settings.preferences_pb")
        }
        val repository = DataStoreStorageHistory(store)
        assertEquals(StorageHistory(), repository.storageHistory.first())

        val day = LocalDate.of(2026, 3, 10)
        val history = StorageHistory(
            samples = listOf(StorageSample(day.minusDays(1), 1, 1_000_000_000_000, 3), StorageSample(day, 4, 5, 6)),
            lastCheck = day
        )
        repository.update { history }
        assertEquals(history, repository.storageHistory.first())

        store.edit { it[stringPreferencesKey("storage_samples")] = "x\n1 2 3\n${day.toEpochDay()} 4 5 6\n" }
        assertEquals(history.samples.takeLast(1), repository.storageHistory.first().samples)
    }
}
