package com.businessdatamanager.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.businessdatamanager.core.data.storage.DataStoreStorageEncryptionState
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.data.storage.MigrationStep
import com.businessdatamanager.core.data.storage.PendingMigration
import com.businessdatamanager.core.data.storage.damagedStorageCopy
import com.businessdatamanager.core.data.storage.damagedStorageState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The state of the stored files survives a damaged file (claude/features/storage-encryption.md). */
class StorageStateTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("storage.preferences_pb") }
    private val copy by lazy { folder.root.resolve("storage_copy.preferences_pb") }
    private val databases by lazy { listOf("common.db", "domain.db").map(folder.root::resolve) }

    /** Every call is a new start of the app. */
    private fun <T> started(block: suspend (DataStoreStorageEncryptionState) -> T): T = runBlocking {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        fun store(file: File, handler: ReplaceFileCorruptionHandler<Preferences>): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(handler, scope = scope) { file }
        val second = store(copy, damagedStorageCopy)
        val first = store(file, damagedStorageState(second) { databases })
        block(DataStoreStorageEncryptionState(first, second)).also { job.cancelAndJoin() }
    }

    private fun damage(file: File) = file.writeBytes(byteArrayOf(0x0A, 0x7F, 1, 2, 3))

    @Test
    fun aDamagedFileLosesNothing() {
        val pending = PendingMigration(MigrationRequest(encrypt = true), MigrationStep.SWAPPING, attempts = 1)
        started {
            it.save(pending, encrypted = true)
            it.setWipeRequested(true)
        }
        damage(file)
        started {
            assertTrue(it.isEncrypted())
            assertTrue(it.isWipeRequested())
            assertEquals(pending, it.pending())
        }
    }

    @Test
    fun aDamagedCopyIsWrittenAgain() {
        started { it.setEncrypted(true) }
        damage(copy)
        started {
            assertTrue(it.isEncrypted())
            it.setWipeRequested(false)
        }
        damage(file)
        assertTrue(started { it.isEncrypted() })
    }

    @Test
    fun withoutACopyTheDatabasesTell() {
        damage(file)
        assertFalse("no databases", started { it.isEncrypted() })

        damage(file)
        databases[0].writeBytes(ByteArray(0))
        databases[1].writeBytes("SQLite format 3\u0000 and the rest".toByteArray())
        assertFalse("plain", started { it.isEncrypted() })

        damage(file)
        databases[1].writeBytes(ByteArray(4096) { (it * 31).toByte() })
        started {
            assertTrue("encrypted", it.isEncrypted())
            assertFalse(it.isWipeRequested())
            assertNull(it.pending())
        }
    }
}
