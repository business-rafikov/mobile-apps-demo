package com.businessdatamanager.core.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.businessdatamanager.core.diagnostics.Diagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real Android Keystore, which JVM tests cannot use (`claude/dev/testing.md`). */
@RunWith(AndroidJUnit4::class)
class KeystoreKeyManagerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = context.noBackupFilesDir.resolve("crypto-test")
    private val masterKey = KeystoreMasterKey()
    private val diagnostics = object : Diagnostics {
        override fun report(error: Throwable, code: String, contextTag: String) = Unit

        override fun event(code: String) = Unit
    }

    private fun manager() = KeyManager(masterKey, KeyFiles(directory), { true }, diagnostics, Dispatchers.IO)

    @After
    fun tearDown() {
        masterKey.delete()
        directory.deleteRecursively()
    }

    @Test
    fun masterKeyWrapsAndUnwraps() {
        masterKey.create()
        assertTrue(masterKey.exists())
        val aead = masterKey.aead()
        val ad = "ad".toByteArray()
        assertArrayEquals("secret".toByteArray(), aead.decrypt(aead.encrypt("secret".toByteArray(), ad), ad))
        masterKey.delete()
        assertFalse(masterKey.exists())
    }

    @Test
    fun keysSurviveARestartWithTheRealKeystore() = runBlocking {
        val first = manager()
        first.generateKeys()
        val dataKey = first.dataKey()

        val second = manager()
        assertEquals(KeyState.READY, second.refresh())
        assertArrayEquals(dataKey, second.dataKey())

        second.deleteKeys()
        assertFalse(masterKey.exists())
        assertEquals(KeyState.NONE, manager().refresh())
    }
}
