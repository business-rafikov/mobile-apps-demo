package com.businessdatamanager.core.data

import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.recovery.RecoveryKeys
import com.businessdatamanager.core.data.recovery.StoredDataWipe
import com.businessdatamanager.core.data.storage.MigrationStore
import com.businessdatamanager.core.data.storage.PendingMigration
import com.businessdatamanager.core.data.storage.WipeStore
import com.businessdatamanager.core.model.record.RecordId
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoredDataWipeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val databases by lazy {
        listOf("common.db", "domain.db-wal").map { folder.root.resolve("databases/$it") }
    }
    private val copies by lazy { folder.root.resolve("copies") }
    private var isRequested = false
    private var encrypted: Boolean? = true
    private var keysDeleted = 0
    private var logsDeleted = 0
    private val wipe by lazy {
        StoredDataWipe(
            requests = object : WipeStore {
                override suspend fun isWipeRequested() = isRequested

                override suspend fun setWipeRequested(requested: Boolean) {
                    isRequested = requested
                }
            },
            storage = object : MigrationStore {
                override suspend fun pending(): PendingMigration? = null

                override suspend fun save(pending: PendingMigration?, encrypted: Boolean?) {
                    this@StoredDataWipeTest.encrypted = encrypted
                }
            },
            files = data.files,
            keys = object : RecoveryKeys {
                override suspend fun refresh() = KeyState.READY

                override suspend fun deleteKeysAndSecrets() {
                    keysDeleted++
                }
            },
            databaseFiles = { databases },
            folders = listOf(copies),
            deleteLogs = { logsDeleted++ }
        )
    }

    @After
    fun tearDown() = data.close()

    @Test
    fun deletesEverythingAndEndsOnlyWhenFinished() = runBlocking {
        databases.forEach { it.withContent(byteArrayOf(1)) }
        copies.resolve("common.db").withContent(byteArrayOf(1))
        val source = folder.newFile().withContent(byteArrayOf(1))
        data.photos().add(Owner.item(RecordId.random()), source, PhotoMimeType.JPEG)
        wipe.request()

        wipe.run()

        assertTrue((databases + copies + data.files.roots()).none { it.exists() })
        assertEquals(1 to 1, keysDeleted to logsDeleted)
        assertEquals(false, encrypted)
        assertTrue("repeated until all modules are done", wipe.isRequested())
        wipe.run()
        wipe.finish()
        assertFalse(wipe.isRequested())
    }

    @Test
    fun aFileThatStaysIsAFailure() {
        // A folder with content in the place of the file cannot be deleted as a file.
        databases.first().resolve("stuck").withContent(byteArrayOf(1))
        assertThrows(IOException::class.java) { runBlocking { wipe.run() } }
        assertEquals("the keys are deleted last", 0, keysDeleted)
    }
}
