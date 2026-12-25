package com.businessdatamanager.core.crypto

import com.businessdatamanager.core.diagnostics.Diagnostics
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters

/**
 * An in-memory [MasterKey]; [invalidate] simulates `KeyPermanentlyInvalidatedException`, [isUnavailable] a Keystore
 * that fails for now.
 */
class FakeMasterKey : MasterKey {
    private var aead: Aead? = null
    private var invalidated = false
    var isUnavailable = false

    override fun exists(): Boolean = available { aead != null }

    override fun create() = available {
        AeadConfig.register()
        aead = KeysetHandle.generateNew(PredefinedAeadParameters.AES256_GCM)
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        invalidated = false
    }

    override fun aead(): Aead {
        available {}
        val key = aead ?: throw MasterKeyInvalidatedException()
        return object : Aead {
            override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
                if (invalidated) throw MasterKeyInvalidatedException()
                return key.encrypt(plaintext, associatedData)
            }

            override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
                if (invalidated) throw MasterKeyInvalidatedException()
                return key.decrypt(ciphertext, associatedData)
            }
        }
    }

    override fun delete() = available { aead = null }

    private inline fun <T> available(block: () -> T): T =
        if (isUnavailable) throw MasterKeyUnavailableException() else block()

    fun invalidate() {
        invalidated = true
    }
}

class FakeConsent(var allowed: Boolean = true) : EncryptionConsent {
    override suspend fun isEncryptionAllowed(): Boolean = allowed
}

/** Records codes only, like the real log. */
class RecordingDiagnostics : Diagnostics {
    val codes = mutableListOf<String>()

    override fun report(error: Throwable, code: String, contextTag: String) {
        codes += code
    }

    override fun event(code: String) {
        codes += code
    }
}
