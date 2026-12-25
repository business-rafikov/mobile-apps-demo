package com.businessdatamanager.core.data

import com.businessdatamanager.core.crypto.EncryptionNotAllowedException
import com.businessdatamanager.core.data.storage.EmptyStorageEncryption
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EmptyStorageEncryptionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val state = FakeEncryptionState()
    private val diagnostics = RecordingDiagnostics()
    private var generated = 0
    private var allowed = true
    private val database by lazy { folder.root.resolve("databases/common.db") }
    private val photos by lazy { folder.root.resolve("files/photos") }

    private val encryption by lazy {
        EmptyStorageEncryption(
            generateKeys = {
                if (!allowed) throw EncryptionNotAllowedException()
                generated++
            },
            state = state,
            databaseFiles = { listOf(database) },
            attachmentRoots = { listOf(photos) },
            log = diagnostics
        )
    }

    @Test
    fun encryptsEmptyStorage() = runBlocking {
        photos.mkdirs() // An empty folder is no data.
        assertTrue(encryption.enable())
        assertTrue(state.encrypted)
        assertEquals(1, generated)
        assertEquals(listOf("convert"), diagnostics.logCalls)
    }

    @Test
    fun leavesExistingDataAlone() = runBlocking {
        database.parentFile.mkdirs()
        database.writeBytes(byteArrayOf(1))
        assertFalse(encryption.enable())
        photos.resolve("owner").mkdirs()
        database.delete()
        photos.resolve("owner/file").writeBytes(byteArrayOf(1))
        assertFalse(encryption.enable())
        assertFalse(state.encrypted)
        assertEquals(0, generated)
    }

    @Test
    fun refusesWhileEncryptionIsNotAllowed() {
        allowed = false
        assertThrows(EncryptionNotAllowedException::class.java) { runBlocking { encryption.enable() } }
        assertFalse(state.encrypted)
    }
}
