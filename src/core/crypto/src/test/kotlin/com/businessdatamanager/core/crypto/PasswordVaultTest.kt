package com.businessdatamanager.core.crypto

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PasswordVaultTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        folder.root.resolve("vault.preferences_pb")
    }
    private val diagnostics = RecordingDiagnostics()
    private val masterKey = FakeMasterKey()
    private val keys by lazy(::newKeys)
    private val vault by lazy { PasswordVault(dataStore, keys, diagnostics) }

    /** A new instance on the same storage simulates an app restart. */
    private fun newKeys() = KeyManager(
        masterKey,
        KeyFiles(folder.root.resolve("crypto")),
        FakeConsent(),
        diagnostics,
        Dispatchers.Unconfined
    )

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun savesAndLoadsThePassword() = runBlocking {
        keys.generateKeys()
        val password = "pässwörd 東京 🔑".toCharArray()
        vault.saveExportPassword(password)

        assertTrue(vault.hasSavedPassword.first())
        assertArrayEquals(password, vault.loadExportPassword())
    }

    @Test
    fun storedValueIsNotPlaintext() = runBlocking {
        keys.generateKeys()
        vault.saveExportPassword("plain-password".toCharArray())
        val stored = dataStore.data.first()[PasswordVault.EXPORT_PASSWORD]!!
        assertFalse(stored.contains("plain-password"))
        assertFalse(
            folder.root.resolve("vault.preferences_pb").readText(Charsets.ISO_8859_1).contains("plain-password")
        )
    }

    @Test
    fun forgetRemovesThePassword() = runBlocking {
        keys.generateKeys()
        vault.saveExportPassword("x".toCharArray())
        vault.forgetExportPassword()
        assertFalse(vault.hasSavedPassword.first())
        assertNull(vault.loadExportPassword())
    }

    @Test
    fun refusesToSaveWithoutKeys() = runBlocking {
        try {
            vault.saveExportPassword("x".toCharArray())
            fail("expected KeyUnavailableException")
        } catch (e: KeyUnavailableException) {
            assertEquals(KeyState.NONE, e.state)
        }
        assertFalse(vault.hasSavedPassword.first())
    }

    @Test
    fun loadsNothingAfterTheKeysAreDeleted() = runBlocking {
        keys.generateKeys()
        vault.saveExportPassword("x".toCharArray())
        keys.deleteKeys()
        assertNull(vault.loadExportPassword())
    }

    @Test
    fun unreadableEntryIsForgottenAndReported() = runBlocking {
        keys.generateKeys()
        dataStore.edit { it[PasswordVault.EXPORT_PASSWORD] = "AAAA" }
        assertNull(vault.loadExportPassword())
        assertFalse(vault.hasSavedPassword.first())
        assertEquals(listOf(PasswordVault.ERROR_UNREADABLE), diagnostics.codes)
    }

    @Test
    fun encodingRoundTripsWithoutStrings() {
        val chars = "aé東🔑".toCharArray()
        val bytes = PasswordVault.encode(chars)
        assertArrayEquals("aé東🔑".toByteArray(Charsets.UTF_8), bytes)
        assertArrayEquals(chars, PasswordVault.decode(bytes))
    }

    @Test
    fun aKeystoreThatFailsForNowKeepsTheEntry() = runBlocking {
        keys.generateKeys()
        vault.saveExportPassword("x".toCharArray())
        masterKey.isUnavailable = true
        val restarted = PasswordVault(dataStore, newKeys(), diagnostics)
        assertNull(restarted.loadExportPassword())
        assertTrue(restarted.hasSavedPassword.first())

        masterKey.isUnavailable = false
        assertArrayEquals("x".toCharArray(), restarted.loadExportPassword())
    }

    @Test
    fun aDamagedFileIsReplacedAndReported() = runBlocking {
        val file = folder.root.resolve("damaged.preferences_pb").apply { writeBytes(byteArrayOf(0x0A, 0x7F, 1, 2, 3)) }
        val replaced = PreferenceDataStoreFactory.create(CryptoModule.damagedVault(diagnostics), scope = scope) { file }
        keys.generateKeys()
        val vault = PasswordVault(replaced, keys, diagnostics)
        assertFalse(vault.hasSavedPassword.first())
        assertEquals(listOf(PasswordVault.ERROR_UNREADABLE), diagnostics.codes)
        vault.saveExportPassword("x".toCharArray())
        assertArrayEquals("x".toCharArray(), vault.loadExportPassword())
    }

    @Test
    fun aFileThatCannotBeReadNowMayHoldAPassword() = runBlocking {
        val unreadable = object : DataStore<Preferences> {
            override val data = flow<Preferences> { throw IOException() }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = throw IOException()
        }
        val vault = PasswordVault(unreadable, keys, diagnostics)
        assertTrue(vault.hasSavedPassword.first())
        assertNull(vault.loadExportPassword())
        assertEquals(listOf(PasswordVault.ERROR_UNREADABLE), diagnostics.codes)
    }
}
