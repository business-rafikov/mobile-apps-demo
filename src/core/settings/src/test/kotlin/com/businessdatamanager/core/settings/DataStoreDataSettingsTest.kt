package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import java.time.Period
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreDataSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        folder.root.resolve("settings.preferences_pb")
    }
    private val repository = DataStoreDataSettings(dataStore)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun everyValueIsStoredAndResetReturnsAllSettingsToTheirDefault() = runBlocking {
        assertEquals(DataSettings(), repository.dataSettings.first())
        val changed = DataSettings(
            keepRecords = Period.ofYears(5),
            cleanupInterval = CleanupInterval.DAILY,
            deleteExpiredTasks = true,
            backupReminder = BackupReminder.OFF,
            lastCleanup = Instant.ofEpochMilli(1),
            remindFrom = Instant.ofEpochMilli(2)
        )
        repository.update { changed }
        assertEquals(changed, repository.dataSettings.first())
        val security = DataStoreSecuritySettings(dataStore)
        security.setAppLock(true)

        repository.resetAll()

        assertEquals(DataSettings(), repository.dataSettings.first())
        assertEquals(SecuritySettings(), security.securitySettings.first())
    }

    @Test
    fun aDamagedPeriodKeepsTheRecords() = runBlocking {
        listOf("", "x", "P0D", "P-5D").forEach { stored ->
            dataStore.edit { it[stringPreferencesKey("keep_records")] = stored }
            assertNull(stored, repository.dataSettings.first().keepRecords)
        }
    }
}
