package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Settings that cannot be read are never taken for "off" (claude/features/settings.md, *Unreadable settings*). */
class SettingsFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file by lazy { folder.root.resolve("settings.preferences_pb") }
    private val dataStore =
        PreferenceDataStoreFactory.create(corruptionHandler = damagedSettings, scope = scope) { file }
    private val security = DataStoreSecuritySettings(dataStore)
    private val exports = DataStoreExportSettings(dataStore)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun anUnreadableFileIsNotTakenForProtectionTurnedOffAndIsReadAgain() = runBlocking {
        // A folder in its place: reading fails, but the content is not damaged.
        file.mkdirs()
        assertEquals(SecuritySettings(isReadable = false), security.securitySettings.first())
        assertTrue(security.securitySettings.first().locksApp)
        assertFalse(exports.exportSettings.first().isReadable)
        assertThrows(IOException::class.java) { runBlocking { security.setAppLock(false) } }

        file.delete()
        val readable = withTimeout(20_000) { security.securitySettings.first { it.isReadable } }
        assertEquals(SecuritySettings(), readable)
    }

    @Test
    fun aDamagedFileIsReplacedWithAppLockOnUntilTheUserHasReadIt() = runBlocking {
        file.writeBytes(byteArrayOf(0x0A, 0x7F, 1, 2, 3))
        assertEquals(SecuritySettings(appLock = true, wereReset = true), security.securitySettings.first())
        assertEquals(ExportSettings(), exports.exportSettings.first())

        security.confirmReset()
        DataStoreSettingsRepository(dataStore) { null }.allowEncryption(Instant.EPOCH)
        val saved = security.securitySettings.first()
        assertTrue(saved.appLock && saved.allowEncryption)
        assertFalse(saved.wereReset)
    }
}
