package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreExportSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        folder.root.resolve("settings.preferences_pb")
    }
    private val repository = DataStoreExportSettings(dataStore)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun theDocumentedDefaultsApply() = runBlocking { assertEquals(ExportSettings(), repository.exportSettings.first()) }

    @Test
    fun everySettingIsStored() = runBlocking {
        val changed = ExportSettings(
            format = DefaultExportFormat.CSV,
            delimiter = '\t',
            includePhotos = true,
            includeAudio = true,
            language = "hi-Latn",
            region = ExportFormatRegion.Region("IN"),
            includeValueKeys = true,
            emailRecipient = "office@example.com",
            subjectTemplate = "Report",
            showPrivacyNotice = false
        )
        repository.update { changed }
        assertEquals(changed, repository.exportSettings.first())

        repository.update { it.copy(region = ExportFormatRegion.Machine, delimiter = null, language = null) }
        assertEquals(
            changed.copy(region = ExportFormatRegion.Machine, delimiter = null, language = null),
            repository.exportSettings.first()
        )
    }

    @Test
    fun unknownStoredValuesFallBackToTheDefaults() = runBlocking {
        dataStore.edit {
            it[stringPreferencesKey("export_format")] = "PDF"
            it[stringPreferencesKey("export_csv_delimiter")] = "|"
            it[stringPreferencesKey("export_format_region")] = "Mars"
        }
        assertEquals(ExportSettings(), repository.exportSettings.first())
    }

    @Test
    fun filesAreEncryptedOnlyWhileEncryptionIsAllowed() = runBlocking {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.update { it.copy(encryptFiles = true) } }
        }
        dataStore.edit { it[booleanPreferencesKey("allow_encryption")] = true }
        repository.update { it.copy(encryptFiles = true) }
        assertTrue(repository.exportSettings.first().encryptFiles)

        dataStore.edit { it[booleanPreferencesKey("allow_encryption")] = false }
        assertFalse(repository.exportSettings.first().encryptFiles)
    }
}
