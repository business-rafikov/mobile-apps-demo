package com.businessdatamanager.whole

import com.businessdatamanager.core.data.recovery.StoredDataWipe
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.config.LegalDocs
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.recovery.MigrationSettings
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** Damaged files with the app's own state never keep the user out (claude/features/storage-encryption.md). */
@HiltAndroidTest
class DamagedFilesTest : WholeAppTest() {
    @Inject
    lateinit var wipe: StoredDataWipe

    @Inject
    lateinit var migrated: MigrationSettings

    @Inject
    lateinit var settings: SettingsRepository

    private fun damage(name: String) =
        RuntimeEnvironment.getApplication().filesDir.resolve("datastore/$name.preferences_pb").run {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(0x0A, 0x7F, 1, 2, 3))
        }

    @Test
    fun aDamagedStorageStateOpensTheApp() {
        damage("storage")
        openAfterOnboarding()
    }

    @Test
    fun aDamagedVaultDoesNotStopDeletingAllData() {
        damage("vault")
        runBlocking { wipe.request() }
        openAfterOnboarding()
        assertFalse(runBlocking { wipe.isRequested() })
    }

    @Test
    fun aFinishedMigrationWithoutConsentLeavesTheSettingOff() = runBlocking {
        migrated.apply(MigrationRequest(encrypt = true))
        assertFalse(settings.encryptStoredData.first())
    }

    @Test
    fun aDamagedDatabaseIsKeptUntilTheUserDeletesIt() {
        val database = RuntimeEnvironment.getApplication().getDatabasePath("common.db")
        database.parentFile?.mkdirs()
        val damaged = ByteArray(8192) { (it * 31).toByte() }
        database.writeBytes(damaged)
        runBlocking { terms.record(LegalDocs.VERSION, "en") }

        app.open()
        app.waitForText(R.string.data_damaged)
        assertArrayEquals(damaged, database.readBytes())

        app.tap(R.string.data_delete_all)
        app.tap(R.string.common_action_delete)
        // The terms acceptance stays, so the app opens empty.
        app.waitForMainPage()
    }
}
