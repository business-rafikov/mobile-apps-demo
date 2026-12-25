package com.businessdatamanager.core.data

import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.recovery.EncryptedDataRecovery
import com.businessdatamanager.core.data.recovery.RecoveryKeys
import com.businessdatamanager.core.data.recovery.RecoveryStatus
import com.businessdatamanager.core.data.storage.DomainDatabaseHandle
import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EncryptedDataRecoveryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos() }
    private val audio by lazy { data.audio() }
    private val diagnostics = RecordingDiagnostics()
    private val keys = object : RecoveryKeys {
        var state = KeyState.CORRUPT
        var deleted = 0

        override suspend fun refresh(): KeyState = state

        override suspend fun deleteKeysAndSecrets() {
            deleted++
            state = KeyState.NONE
        }
    }
    private val domainDatabase = object : DomainDatabaseHandle {
        override suspend fun isIntact(thorough: Boolean) = true

        var closed = false

        override suspend fun close() {
            closed = true
        }

        override suspend fun compact() = Unit
    }
    private val databaseFiles by lazy {
        listOf("common.db", "domain.db", "domain.db-wal").map { folder.root.resolve("databases/$it") }
    }
    private val recovery by lazy {
        EncryptedDataRecovery(
            keys,
            data.encryption,
            data.source,
            setOf(domainDatabase),
            photos,
            audio,
            data.files,
            { databaseFiles },
            diagnostics,
            log = diagnostics
        )
    }

    private fun source() = folder.newFile().withContent(byteArrayOf(1))

    @After
    fun tearDown() = data.close()

    @Test
    fun recoveryIsNeededOnlyWhenEncryptedDataCannotBeRead() {
        assertFalse(RecoveryStatus(KeyState.NONE, isStorageEncrypted = false).isNeeded)
        assertFalse(RecoveryStatus(KeyState.READY, isStorageEncrypted = true).isNeeded)
        assertTrue(RecoveryStatus(KeyState.CORRUPT, isStorageEncrypted = false).isNeeded)
        assertTrue(RecoveryStatus(KeyState.INVALIDATED, isStorageEncrypted = true).isNeeded)
        // An interrupted cleanup can leave encrypted databases without keys.
        assertTrue(RecoveryStatus(KeyState.NONE, isStorageEncrypted = true).isNeeded)
    }

    @Test
    fun encryptedStorageIsDeletedCompletely() = runBlocking {
        data.encryption.encrypted = true
        photos.add(Owner.item(RecordId.random()), source(), PhotoMimeType.JPEG)
        audio.add(Owner.item(RecordId.random()), source(), kotlin.time.Duration.parse("1s"))
        databaseFiles.forEach { it.withContent(byteArrayOf(1)) }
        assertTrue(recovery.check().deletesStoredData)

        recovery.cleanUp()

        assertTrue(data.closed)
        assertTrue(domainDatabase.closed)
        assertTrue(databaseFiles.none { it.exists() })
        assertEquals(
            "converted once the keys are checked, then deleted",
            listOf("convert", "clear"),
            diagnostics.logCalls
        )
        assertFalse(data.filesRoot.resolve("photos").exists())
        assertFalse(data.filesRoot.resolve("audio").exists())
        assertFalse(data.encryption.encrypted)
        assertEquals(1, keys.deleted)
        assertEquals(listOf(EncryptedDataRecovery.EVENT_CLEANUP), diagnostics.codes)
        assertFalse(recovery.check().isNeeded)
    }

    @Test
    fun termsAcceptanceSurvivesTheCleanup() = runBlocking {
        val terms = TermsAcceptanceStore(data.system, data.clock)
        terms.record("terms=1.0;privacy=1.0", "en")
        data.encryption.encrypted = true

        recovery.cleanUp()

        // system.db is never encrypted and never part of the cleanup (claude/data/system-db.md).
        assertEquals("terms=1.0;privacy=1.0", terms.latest()?.docsVersion)
        assertTrue(databaseFiles.none { it.name.startsWith("system") })
    }

    @Test
    fun plainStorageLosesOnlyEncryptedAttachments() = runBlocking {
        val record = Owner.item(RecordId.random())
        val plain = photos.add(record, source(), PhotoMimeType.JPEG)
        data.encryption.encrypted = true
        val encrypted = photos.add(record, source(), PhotoMimeType.JPEG)
        // An interrupted migration: plain databases, but one encrypted file.
        data.encryption.encrypted = false
        databaseFiles.forEach { it.withContent(byteArrayOf(1)) }
        assertFalse(recovery.check().deletesStoredData)

        recovery.cleanUp()

        assertEquals(listOf(plain.id), photos.list(record).map { it.id })
        assertFalse(data.filesRoot.resolve("photos/${record.id}/${encrypted.id}.jpg").exists())
        assertTrue(databaseFiles.all { it.exists() })
        assertEquals(1, keys.deleted)
    }

    @Test
    fun cleanupCanRunAgain() = runBlocking {
        data.encryption.encrypted = true
        recovery.cleanUp()
        recovery.cleanUp()
        assertEquals(2, keys.deleted)
        assertFalse(data.encryption.encrypted)
    }
}
