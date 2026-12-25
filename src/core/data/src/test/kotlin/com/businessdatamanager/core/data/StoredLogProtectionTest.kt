package com.businessdatamanager.core.data

import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.crypto.KeyUnavailableException
import com.businessdatamanager.core.data.storage.StoredLogProtection
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StoredLogProtectionTest {
    private val state = FakeEncryptionState()
    private var keyState: KeyState? = KeyState.READY
    private var asked = 0
    private val aead: Aead by lazy {
        AeadConfig.register()
        KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }
    private val protection = StoredLogProtection(state, { keyState }) {
        asked++
        aead
    }

    @Test
    fun theLogIsEncryptedWithTheKeysOfTheApp() = runBlocking {
        state.encrypted = true
        val current = protection.current()
        val cipher = checkNotNull(current.cipher)
        val plain = "entry".encodeToByteArray()

        assertEquals(true, current.encrypted)
        assertFalse(cipher.encrypt(plain).decodeToString().contains("entry"))
        assertArrayEquals(plain, cipher.decrypt(cipher.encrypt(plain)))
    }

    @Test
    fun keysThatAreNotReadyAreNeverChecked() = runBlocking {
        state.encrypted = true
        listOf(null, KeyState.NONE, KeyState.CORRUPT, KeyState.INVALIDATED).forEach {
            keyState = it
            assertNull(protection.current().cipher)
        }
        assertEquals(0, asked)
    }

    @Test
    fun keysDeletedMeanwhileCountAsMissing() = runBlocking {
        val gone = StoredLogProtection(state, { KeyState.READY }) { throw KeyUnavailableException(KeyState.NONE) }
        assertNull(gone.current().cipher)
        assertNotNull(protection.current().cipher)
    }
}
