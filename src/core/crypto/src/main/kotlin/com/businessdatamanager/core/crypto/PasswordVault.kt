package com.businessdatamanager.core.crypto

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.google.crypto.tink.Aead
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.GeneralSecurityException
import java.util.Base64
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

/**
 * The remembered export password (Settings → Security → "Remember export password", `claude/features/export.md`).
 * Stored in its own DataStore file, encrypted with the secrets AEAD of [KeyManager]; never in plaintext. Passwords are
 * passed as `CharArray`; the caller clears its arrays, the vault clears its own copies.
 */
class PasswordVault internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val keys: KeyManager,
    private val diagnostics: Diagnostics
) {
    /** While the file cannot be read, a password may be in it: `true`, so that its keys are kept; then tried again. */
    val hasSavedPassword: Flow<Boolean> = dataStore.data.map { EXPORT_PASSWORD in it }.retryWhen { error, _ ->
        if (error !is IOException) return@retryWhen false
        emit(true)
        delay(RETRY_AFTER)
        true
    }

    /**
     * @throws KeyUnavailableException when the keys are not ready (encryption not allowed, or needing recovery)
     */
    suspend fun saveExportPassword(password: CharArray) {
        val aead = keys.secretsAead()
        val plain = encode(password)
        val encrypted = try {
            aead.encrypt(plain, AD_EXPORT_PASSWORD)
        } finally {
            plain.fill(0)
        }
        dataStore.edit { it[EXPORT_PASSWORD] = Base64.getEncoder().encodeToString(encrypted) }
    }

    /**
     * The saved password, or `null` when none is saved, its file cannot be read or the keys are not ready. An entry
     * that cannot be decrypted is forgotten: the keys are in memory by then, so a Keystore that fails for now is not
     * the reason.
     */
    suspend fun loadExportPassword(): CharArray? {
        val stored = storedOrNull()
        val aead = stored?.let { aeadOrNull() }
        val plain = aead?.let { decrypt(it, stored) }
        return plain?.let {
            try {
                decode(it)
            } finally {
                it.fill(0)
            }
        }
    }

    private suspend fun storedOrNull(): String? = try {
        dataStore.data.first()[EXPORT_PASSWORD]
    } catch (e: IOException) {
        diagnostics.report(e, ERROR_UNREADABLE, CONTEXT_LOAD)
        null
    }

    private suspend fun aeadOrNull(): Aead? = try {
        keys.secretsAead()
    } catch (_: KeyUnavailableException) {
        null
    }

    /** `null` (and the entry forgotten) when the stored value cannot be decrypted. */
    private suspend fun decrypt(aead: Aead, stored: String): ByteArray? = try {
        aead.decrypt(Base64.getDecoder().decode(stored), AD_EXPORT_PASSWORD)
    } catch (e: GeneralSecurityException) {
        unreadable(e)
    } catch (e: IllegalArgumentException) {
        unreadable(e)
    }

    private suspend fun unreadable(error: Throwable): ByteArray? {
        diagnostics.report(error, ERROR_UNREADABLE, CONTEXT_LOAD)
        try {
            forgetExportPassword()
        } catch (_: IOException) {
            // The next loading tries again.
        }
        return null
    }

    suspend fun forgetExportPassword() {
        dataStore.edit { it.remove(EXPORT_PASSWORD) }
    }

    internal companion object {
        const val FILE = "vault"
        val EXPORT_PASSWORD = stringPreferencesKey("export_password")
        val AD_EXPORT_PASSWORD = "bdm.vault.export_password.v1".toByteArray()
        const val ERROR_UNREADABLE = "crypto.vault.unreadable"
        const val CONTEXT_LOAD = "crypto.vault.load"
        val RETRY_AFTER = 5.seconds

        /** UTF-8 without creating a `String`, which could not be cleared. */
        fun encode(chars: CharArray): ByteArray {
            val buffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
            return ByteArray(buffer.remaining()).also { buffer.get(it) }.also { buffer.array().fill(0) }
        }

        fun decode(bytes: ByteArray): CharArray {
            val buffer = Charsets.UTF_8.decode(ByteBuffer.wrap(bytes))
            return CharArray(buffer.remaining()).also { buffer.get(it) }.also { buffer.array().fill('\u0000') }
        }
    }
}
