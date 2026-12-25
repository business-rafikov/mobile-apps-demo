package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.DatabaseCopier
import com.businessdatamanager.core.data.storage.MigrationCopies
import com.businessdatamanager.core.data.storage.MigrationFiles
import com.businessdatamanager.core.data.storage.MigrationKeys
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.data.storage.MigrationResult
import com.businessdatamanager.core.data.storage.MigrationStep
import com.businessdatamanager.core.data.storage.MigrationStore
import com.businessdatamanager.core.data.storage.PendingMigration
import com.businessdatamanager.core.data.storage.StorageEncryptionMigration
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.StoredAttachment
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** SQLCipher itself runs only on a device (`SqlCipherCopierTest`); here a fake marks the copies by a first byte. */
class StorageEncryptionMigrationTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val databases by lazy { folder.root.resolve("databases") }
    private val common by lazy { databases.resolve("common.db") }
    private val domain by lazy { databases.resolve("domain.db") }
    private val live by lazy { AttachmentFiles(folder.root.resolve("files")) { TestData.STREAMING_AEAD } }
    private val copies by lazy { AttachmentFiles(folder.root.resolve("files/copies")) { copyAead() } }
    private val photo = StoredAttachment(AttachmentKind.PHOTO, "p1", "owner", "p1.jpg", encrypted = false)
    private val clip = StoredAttachment(AttachmentKind.AUDIO, "a1", "owner", "a1.m4a", encrypted = false)
    private val gone = StoredAttachment(AttachmentKind.PHOTO, "p2", "owner", "p2.jpg", encrypted = false)

    private val copier = FakeCopier()
    private val keys = FakeKeys()
    private val store = FakeStore()
    private val diagnostics = RecordingDiagnostics()
    private var copyAead = { TestData.STREAMING_AEAD }
    private var freeBytes = Long.MAX_VALUE / 2

    private val migration by lazy {
        val files =
            MigrationFiles(listOf(common, domain), common, live, copies, databases.resolve("copies")) { freeBytes }
        StorageEncryptionMigration(
            MigrationCopies(files, copier, keys),
            keys,
            store,
            store,
            diagnostics,
            log = diagnostics,
            Dispatchers.Unconfined
        )
    }

    private inner class FakeCopier : DatabaseCopier {
        var rows = listOf(photo, clip, gone)
        var onCopy: (File) -> Unit = {}

        override fun copy(source: File, sourceKey: ByteArray?, target: File, targetKey: ByteArray?) {
            onCopy(source)
            assertEquals("the key fits the source", source.readBytes()[0] == ENCRYPTED, sourceKey != null)
            val mark = if (targetKey != null) ENCRYPTED else PLAIN
            target.writeBytes(byteArrayOf(mark) + source.readBytes().drop(1))
        }

        override fun attachments(database: File, key: ByteArray?) = rows

        override fun markAttachments(database: File, key: ByteArray?, encrypted: Boolean) {
            rows = rows.map { it.copy(encrypted = encrypted) }
        }
    }

    private class FakeKeys : MigrationKeys {
        var exist = false

        override suspend fun generate() {
            exist = true
        }

        override suspend fun dataKey(): ByteArray = ByteArray(32).also { check(exist) }

        override suspend fun release() {
            exist = false
        }
    }

    private class FakeStore :
        StorageEncryptionState,
        MigrationStore {
        var encrypted = false
        var pending: PendingMigration? = null

        override suspend fun isEncrypted() = encrypted

        override suspend fun setEncrypted(encrypted: Boolean) {
            this.encrypted = encrypted
        }

        override suspend fun pending() = pending

        override suspend fun save(pending: PendingMigration?, encrypted: Boolean?) {
            this.pending = pending
            encrypted?.let { this.encrypted = it }
        }
    }

    @Before
    fun createData() {
        common.withContent(byteArrayOf(PLAIN, 1))
        domain.withContent(byteArrayOf(PLAIN, 2))
        File("${common.path}-wal").withContent(byteArrayOf(9))
        file(photo).withContent(CONTENT)
        file(clip).withContent(CONTENT)
        folder.root.resolve("files/photos/owner/orphan.jpg").withContent(CONTENT)
    }

    private fun file(attachment: StoredAttachment) = live.file(attachment.kind, attachment.ownerId, attachment.fileName)

    private fun assertNoCopies() {
        assertFalse(databases.resolve("copies").exists())
        assertTrue(copies.roots().none { it.exists() })
    }

    private fun assertUnchanged() {
        assertArrayEquals(byteArrayOf(PLAIN, 1), common.readBytes())
        assertArrayEquals(byteArrayOf(PLAIN, 2), domain.readBytes())
        assertArrayEquals(CONTENT, file(photo).readBytes())
        assertFalse(store.encrypted)
        assertNull(store.pending)
        assertFalse("keys nobody needs are deleted", keys.exist)
        assertNoCopies()
    }

    private fun assertEncrypted() = runBlocking {
        assertArrayEquals(byteArrayOf(ENCRYPTED, 1), common.readBytes())
        assertArrayEquals(byteArrayOf(ENCRYPTED, 2), domain.readBytes())
        assertFalse(File("${common.path}-wal").exists())
        assertFalse(file(photo).readBytes().contentEquals(CONTENT))
        listOf(photo, clip).forEach {
            val plain = live.open(it.kind, it.ownerId, it.fileName, it.id, encrypted = true).use { s -> s.readBytes() }
            assertArrayEquals(CONTENT, plain)
        }
        assertFalse("no plain file is left", folder.root.resolve("files/photos/owner/orphan.jpg").exists())
        assertTrue(store.encrypted)
        assertNoCopies()
    }

    @Test
    fun encryptsAndDecryptsEverything() = runBlocking {
        migration.request(MigrationRequest(encrypt = true))
        assertEquals(MigrationRequest(encrypt = true), migration.requested())
        assertEquals(MigrationResult.Done, migration.run())
        assertEncrypted()
        assertEquals(MigrationRequest(encrypt = true), migration.completed())
        migration.acknowledge()
        assertNull(store.pending)
        assertTrue(keys.exist)

        migration.request(MigrationRequest(encrypt = false, disallowEncryption = true))
        assertEquals(MigrationResult.Done, migration.run())
        assertArrayEquals(byteArrayOf(PLAIN, 1), common.readBytes())
        assertArrayEquals(CONTENT, file(photo).readBytes())
        assertEquals(true, migration.completed()?.disallowEncryption)
        migration.acknowledge()
        assertFalse(store.encrypted)
        assertFalse(keys.exist)
    }

    @Test
    fun aFailedCopyLeavesTheDataUnchanged() = runBlocking {
        copier.onCopy = { if (it == domain) throw IOException() }
        migration.request(MigrationRequest(encrypt = true))
        assertEquals(MigrationResult.Failed(), migration.run())
        assertUnchanged()
        assertTrue(StorageEncryptionMigration.ERROR_FAILED in diagnostics.codes)
    }

    @Test
    fun cancellingLeavesTheDataUnchanged() {
        copier.onCopy = { if (it == domain) throw CancellationException() }
        runBlocking { migration.request(MigrationRequest(encrypt = true)) }
        assertThrows(CancellationException::class.java) { runBlocking { migration.run() } }
        assertUnchanged()
    }

    @Test
    fun tooLittleSpaceIsReportedBeforeAnythingIsWritten() = runBlocking {
        freeBytes = MigrationCopies.MARGIN
        migration.request(MigrationRequest(encrypt = true))
        val size = 2L + 2 + 1 + 3 * CONTENT.size
        assertEquals(MigrationResult.Failed(size), migration.run())
        assertUnchanged()
    }

    @Test
    fun anInterruptedCopyStartsOverButNotForever() = runBlocking {
        databases.resolve("copies/common.db").withContent(byteArrayOf(7))
        store.pending = PendingMigration(MigrationRequest(encrypt = true), attempts = 1)
        assertTrue(migration.finishInterrupted())
        assertEquals(MigrationResult.Done, migration.run())
        assertEncrypted()

        store.encrypted = false
        store.pending = PendingMigration(
            MigrationRequest(encrypt = true),
            attempts = StorageEncryptionMigration.MAX_ATTEMPTS
        )
        assertEquals(MigrationResult.Failed(), migration.run())
        assertNull(store.pending)
    }

    @Test
    fun theLogIsDecryptedBeforeTheKeysAreDeleted() = runBlocking {
        keys.exist = true
        var keysExisted = false
        diagnostics.onConvert = { keysExisted = keys.exist }

        migration.acknowledge()

        assertTrue(keysExisted)
        assertFalse(keys.exist)
    }

    @Test
    fun anInterruptedReplacementIsFinished() = runBlocking {
        // Ended after common.db was replaced and the old domain.db deleted: its copy is the only one left.
        keys.exist = true
        common.writeBytes(byteArrayOf(ENCRYPTED, 1))
        File("${common.path}-wal").delete()
        domain.delete()
        databases.resolve("copies/domain.db").withContent(byteArrayOf(ENCRYPTED, 2))
        live.copyTo(copies, photo, encrypt = true)
        live.copyTo(copies, clip, encrypt = true)
        store.encrypted = true
        store.pending = PendingMigration(MigrationRequest(encrypt = true), MigrationStep.SWAPPING)

        assertTrue(migration.finishInterrupted())
        assertEncrypted()
        assertEquals(MigrationStep.DONE, store.pending?.step)
        // Again, as after an end right before the state was saved.
        store.pending = store.pending?.copy(step = MigrationStep.SWAPPING)
        assertTrue(migration.finishInterrupted())
        assertEncrypted()
    }

    @Test
    fun aDamagedCopyOfAnyFileIsNoticed() = runBlocking {
        copier.rows = (1..12).map { photo.copy(id = "p$it", fileName = "p$it.jpg") }
        copier.rows.forEach { file(it).withContent(CONTENT) }
        val otherKey = KeysetHandle.generateNew(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB)
            .getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
        var written = 0
        copyAead = {
            val isDamaged = copies.file(photo.kind, photo.ownerId, "p8.jpg.tmp").exists()
            if (isDamaged) otherKey.also { written++ } else TestData.STREAMING_AEAD
        }
        migration.request(MigrationRequest(encrypt = true))

        assertEquals(MigrationResult.Failed(), migration.run())

        assertEquals("the copy was damaged", 1, written)
        assertUnchanged()
    }

    private companion object {
        const val PLAIN: Byte = 0
        const val ENCRYPTED: Byte = 1
        val CONTENT = ByteArray(10_000) { it.toByte() }
    }
}
