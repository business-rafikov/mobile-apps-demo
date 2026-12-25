package com.businessdatamanager.core.crypto

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KeyManagerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val masterKey = FakeMasterKey()
    private val consent = FakeConsent()
    private val diagnostics = RecordingDiagnostics()
    private val directory by lazy { folder.root.resolve("crypto") }

    /** A new instance on the same storage simulates an app restart. */
    private fun manager() = KeyManager(masterKey, KeyFiles(directory), consent, diagnostics, Dispatchers.Unconfined)

    private fun file(name: String) = directory.resolve(name)

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit): T {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return e
            throw e
        }
        fail("expected ${T::class.simpleName}")
        error("unreachable")
    }

    @Test
    fun noKeysByDefault() = runBlocking {
        assertEquals(KeyState.NONE, manager().refresh())
        assertFalse(directory.exists())
        assertFalse(masterKey.exists())
    }

    @Test
    fun keysAreNeverGeneratedWithoutConsent() = runBlocking {
        consent.allowed = false
        val keys = manager()
        assertThrows<EncryptionNotAllowedException> { runBlocking { keys.generateKeys() } }
        assertEquals(KeyState.NONE, keys.refresh())
        assertFalse(directory.exists())
        assertFalse(masterKey.exists())
    }

    @Test
    fun generatedKeysWork() = runBlocking {
        val keys = manager()
        keys.generateKeys()
        assertEquals(KeyState.READY, keys.state.value)
        assertEquals(KeyManager.DATA_KEY_BYTES, keys.dataKey().size)

        val secret = "secret".toByteArray()
        assertArrayEquals(secret, keys.secretsAead().let { it.decrypt(it.encrypt(secret, AD), AD) })

        val streaming = keys.streamingAead()
        val sink = ByteArrayOutputStream()
        streaming.newEncryptingStream(sink, AD).use { it.write(secret) }
        val plain = streaming.newDecryptingStream(sink.toByteArray().inputStream(), AD).use { it.readBytes() }
        assertArrayEquals(secret, plain)
    }

    @Test
    fun noPlaintextKeyOnDisk() = runBlocking {
        val keys = manager()
        keys.generateKeys()
        val dataKey = keys.dataKey()
        KeyFiles.NAMES.map(::file).filter { it.isFile }.forEach { file ->
            assertFalse(file.name, file.readBytes().asList().windowed(dataKey.size).contains(dataKey.asList()))
        }
    }

    @Test
    fun keysSurviveARestart() = runBlocking {
        val first = manager()
        first.generateKeys()
        val ciphertext = first.secretsAead().encrypt("x".toByteArray(), AD)

        val second = manager()
        assertEquals(KeyState.READY, second.refresh())
        assertArrayEquals(first.dataKey(), second.dataKey())
        assertArrayEquals("x".toByteArray(), second.secretsAead().decrypt(ciphertext, AD))
    }

    @Test
    fun generatingTwiceKeepsTheKeys() = runBlocking {
        val keys = manager()
        keys.generateKeys()
        val dataKey = keys.dataKey()
        keys.generateKeys()
        assertArrayEquals(dataKey, keys.dataKey())
    }

    @Test
    fun invalidatedMasterKeyIsReported() = runBlocking {
        manager().generateKeys()
        masterKey.invalidate()

        val keys = manager()
        assertEquals(KeyState.INVALIDATED, keys.refresh())
        assertTrue(keys.state.value!!.needsRecovery)
        assertEquals(
            KeyState.INVALIDATED,
            assertThrows<KeyUnavailableException> {
                runBlocking { keys.dataKey() }
            }.state
        )
        assertEquals(listOf(KeyManager.ERROR_INVALIDATED), diagnostics.codes.distinct())
    }

    @Test
    fun missingMasterKeyWithKeyFilesIsInvalidated() = runBlocking {
        manager().generateKeys()
        masterKey.delete()

        assertEquals(KeyState.INVALIDATED, manager().refresh())
        assertTrue(KeyManager.EVENT_MASTER_KEY_MISSING in diagnostics.codes)
    }

    @Test
    fun damagedKeyFileIsCorrupt() = runBlocking {
        manager().generateKeys()
        val bytes = file(KeyFiles.FILES_KEYSET).readBytes()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
        file(KeyFiles.FILES_KEYSET).writeBytes(bytes)

        assertEquals(KeyState.CORRUPT, manager().refresh())
        assertEquals(listOf(KeyManager.ERROR_CORRUPT), diagnostics.codes)
    }

    @Test
    fun missingKeyFileIsCorrupt() = runBlocking {
        manager().generateKeys()
        file(KeyFiles.DATA_KEY).delete()
        assertEquals(KeyState.CORRUPT, manager().refresh())
    }

    @Test
    fun keyFilesAreBoundToTheirPurpose() = runBlocking {
        manager().generateKeys()
        // A keyset in the wrong place fails to unwrap because the associated data differs.
        file(KeyFiles.SECRETS_KEYSET).writeBytes(file(KeyFiles.FILES_KEYSET).readBytes())
        assertEquals(KeyState.CORRUPT, manager().refresh())
    }

    @Test
    fun interruptedGenerationIsDiscarded() = runBlocking {
        manager().generateKeys()
        file(KeyFiles.COMPLETE).delete()
        file(KeyFiles.SECRETS_KEYSET).delete()
        file("${KeyFiles.DATA_KEY}.tmp").writeBytes(byteArrayOf(1))

        assertEquals(KeyState.NONE, manager().refresh())
        assertFalse(masterKey.exists())
        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }

    @Test
    fun keysThatWorkAreKeptWithoutTheirMarker() = runBlocking {
        manager().generateKeys()
        val dataKey = manager().dataKey()
        file(KeyFiles.COMPLETE).delete()

        masterKey.isUnavailable = true
        assertEquals(KeyState.UNAVAILABLE, manager().refresh())
        masterKey.isUnavailable = false

        val keys = manager()
        assertEquals(KeyState.READY, keys.refresh())
        assertArrayEquals(dataKey, keys.dataKey())
        assertTrue(file(KeyFiles.COMPLETE).isFile)
    }

    @Test
    fun keysThatCanDecryptNothingAreDiscardedWithoutTheirMarker() = runBlocking {
        manager().generateKeys()
        file(KeyFiles.COMPLETE).delete()
        masterKey.delete()

        assertEquals(KeyState.NONE, manager().refresh())
        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }

    @Test
    fun keysNeedingRecoveryAreNotReplacedSilently() = runBlocking {
        manager().generateKeys()
        file(KeyFiles.DATA_KEY).delete()
        val keys = manager()
        assertEquals(
            KeyState.CORRUPT,
            assertThrows<KeyUnavailableException> {
                runBlocking { keys.generateKeys() }
            }.state
        )
    }

    @Test
    fun deleteKeysRemovesEverything() = runBlocking {
        val keys = manager()
        keys.generateKeys()
        val old = keys.dataKey()

        keys.deleteKeys()
        assertEquals(KeyState.NONE, keys.state.value)
        assertFalse(masterKey.exists())
        assertEquals(emptyList<String>(), directory.list()!!.toList())
        assertEquals(KeyState.NONE, assertThrows<KeyUnavailableException> { runBlocking { keys.dataKey() } }.state)

        keys.generateKeys()
        assertNotEquals(old.asList(), keys.dataKey().asList())
    }

    @Test
    fun aKeystoreThatFailsForNowLosesNothing() = runBlocking {
        manager().generateKeys()
        val dataKey = manager().dataKey()
        masterKey.isUnavailable = true

        val keys = manager()
        assertEquals(KeyState.UNAVAILABLE, keys.refresh())
        assertFalse(keys.state.value!!.needsRecovery)
        assertThrows<KeyUnavailableException> { runBlocking { keys.dataKey() } }
        assertThrows<KeyUnavailableException> { runBlocking { keys.generateKeys() } }
        assertEquals(listOf(KeyManager.ERROR_UNAVAILABLE), diagnostics.codes.distinct())

        masterKey.isUnavailable = false
        assertEquals(KeyState.READY, keys.refresh())
        assertArrayEquals(dataKey, keys.dataKey())
    }

    @Test
    fun keysThatCannotBeCreatedAreReported() = runBlocking {
        masterKey.isUnavailable = true
        val keys = manager()
        assertThrows<KeyUnavailableException> { runBlocking { keys.generateKeys() } }
        assertTrue(KeyManager.ERROR_CREATE in diagnostics.codes)

        masterKey.isUnavailable = false
        keys.generateKeys()
        assertEquals(KeyState.READY, keys.state.value)
    }

    @Test
    fun keysAreDeletedAlsoWhenTheKeystoreFails() = runBlocking {
        val keys = manager()
        keys.generateKeys()
        masterKey.isUnavailable = true
        keys.deleteKeys()
        assertEquals(emptyList<String>(), directory.list()!!.toList())

        masterKey.isUnavailable = false
        assertEquals(KeyState.NONE, manager().refresh())
        assertFalse(masterKey.exists())
    }

    private companion object {
        val AD = "test".toByteArray()
    }
}
