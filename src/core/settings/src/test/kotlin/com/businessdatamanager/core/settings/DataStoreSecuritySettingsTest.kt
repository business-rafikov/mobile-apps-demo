package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSecuritySettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        folder.root.resolve("settings.preferences_pb")
    }
    private val repository = DataStoreSecuritySettings(dataStore)
    private val settings = DataStoreSettingsRepository(dataStore) { null }
    private val exports = DataStoreExportSettings(dataStore)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun theDocumentedDefaultsApply() = runBlocking {
        assertEquals(SecuritySettings(), repository.securitySettings.first())
        settings.allowEncryption(Instant.EPOCH)
        assertTrue("on once encryption is allowed", repository.securitySettings.first().encryptBackups)
    }

    @Test
    fun appLockNeedsNoEncryption() = runBlocking {
        repository.setAppLock(true)
        repository.setAutoLock(AutoLock.FIFTEEN_MINUTES)
        assertEquals(
            SecuritySettings(appLock = true, autoLock = AutoLock.FIFTEEN_MINUTES),
            repository.securitySettings.first()
        )
        assertThrows(IllegalStateException::class.java) { runBlocking { repository.setEncryptBackups(true) } }
        Unit
    }

    @Test
    fun turningEncryptionOffResetsEverySettingBelowIt() = runBlocking {
        settings.allowEncryption(Instant.EPOCH)
        settings.setEncryptStoredData(true)
        repository.setEncryptBackups(false)
        repository.setAppLock(true)
        exports.update { it.copy(encryptFiles = true, rememberPassword = true) }

        repository.disallowEncryption()
        assertEquals(SecuritySettings(appLock = true), repository.securitySettings.first())
        assertNull(settings.encryptionConsentAt.first())

        settings.allowEncryption(Instant.EPOCH)
        assertEquals(
            SecuritySettings(allowEncryption = true, encryptBackups = true, appLock = true),
            repository.securitySettings.first()
        )
        assertFalse(exports.exportSettings.first().encryptFiles)
        assertFalse(exports.exportSettings.first().rememberPassword)
    }
}
