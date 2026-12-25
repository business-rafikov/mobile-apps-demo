package com.businessdatamanager.core.data.storage

import com.businessdatamanager.core.crypto.KeyManager
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.crypto.KeyUnavailableException
import com.businessdatamanager.core.diagnostics.LogCipher
import com.businessdatamanager.core.diagnostics.LogProtection
import com.businessdatamanager.core.diagnostics.LogProtectionProvider
import com.google.crypto.tink.Aead
import java.io.IOException

/**
 * The diagnostics log follows the storage encryption (`claude/main/robustness.md`, *Local diagnostics log*).
 *
 * @param keyState the last known state; the keys are never checked from here, because a failed check is recorded in
 *   the log again
 */
internal class StoredLogProtection(
    private val state: StorageEncryptionState,
    private val keyState: () -> KeyState?,
    private val aead: suspend () -> Aead
) : LogProtectionProvider {
    constructor(state: StorageEncryptionState, keys: KeyManager) : this(state, { keys.state.value }, keys::secretsAead)

    override suspend fun current(): LogProtection = try {
        LogProtection(state.isEncrypted(), cipher())
    } catch (_: IOException) {
        LogProtection.UNKNOWN
    }

    private suspend fun cipher(): LogCipher? {
        if (keyState() != KeyState.READY) return null
        return try {
            AeadLogCipher(aead())
        } catch (_: KeyUnavailableException) {
            null
        }
    }
}

private class AeadLogCipher(private val aead: Aead) : LogCipher {
    override fun encrypt(plain: ByteArray): ByteArray = aead.encrypt(plain, PURPOSE)

    override fun decrypt(encrypted: ByteArray): ByteArray = aead.decrypt(encrypted, PURPOSE)

    private companion object {
        /** Persisted: never change it. */
        val PURPOSE = "diagnostics.log".encodeToByteArray()
    }
}
