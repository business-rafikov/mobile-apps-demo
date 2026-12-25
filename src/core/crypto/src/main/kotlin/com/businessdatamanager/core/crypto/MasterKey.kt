package com.businessdatamanager.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import androidx.annotation.RequiresApi
import com.google.crypto.tink.Aead
import com.google.crypto.tink.integration.android.AndroidKeystore
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyException
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.BadPaddingException
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator

/**
 * The Keystore-backed master key that wraps every other key (`claude/features/storage-encryption.md`, *Key
 * management*). Non-exportable AES-256-GCM. An interface so JVM tests can use an in-memory fake.
 *
 * Every function, those of the returned [Aead] included, throws [MasterKeyInvalidatedException] when the key can never
 * work again and [MasterKeyUnavailableException] when the Keystore failed and may work later.
 */
interface MasterKey {
    fun exists(): Boolean

    /** Creates the key; StrongBox-backed when the device has StrongBox. Replaces an existing key. */
    fun create()

    /**
     * The AEAD that wraps the other keys.
     *
     * @throws java.security.GeneralSecurityException when the key is missing, invalidated or unusable
     */
    fun aead(): Aead

    fun delete()
}

/** [MasterKey] in the Android Keystore under [ALIAS]. */
internal class KeystoreMasterKey : MasterKey {
    override fun exists(): Boolean = keystoreMapped { keyStore().containsAlias(ALIAS) }

    override fun create() = keystoreMapped {
        delete()
        val strongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && generateInStrongBox()
        if (!strongBox) generate(spec().build())
    }

    override fun aead(): Aead = MappingAead(keystoreMapped { AndroidKeystore.getAead(ALIAS) })

    override fun delete() = keystoreMapped {
        val store = keyStore()
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
    }

    /** `false` when the device has no StrongBox (API 28+ only); the caller then uses the normal Keystore. */
    @RequiresApi(Build.VERSION_CODES.P)
    private fun generateInStrongBox(): Boolean = try {
        generate(spec().setIsStrongBoxBacked(true).build())
        true
    } catch (_: StrongBoxUnavailableException) {
        false
    }

    private fun spec() = KeyGenParameterSpec.Builder(
        ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
        .setKeySize(KEY_BITS)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)

    private fun generate(spec: KeyGenParameterSpec) {
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private class MappingAead(private val delegate: Aead) : Aead {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
            keystoreMapped { delegate.encrypt(plaintext, associatedData) }

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray =
            keystoreMapped { delegate.decrypt(ciphertext, associatedData) }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "bdm_master_v1"
        const val KEY_BITS = 256
    }
}

/** Turns platform exceptions into the two exceptions of [MasterKey]; damaged content keeps its own. */
internal inline fun <T> keystoreMapped(block: () -> T): T = try {
    block()
} catch (e: GeneralSecurityException) {
    throw mapped(e)
} catch (e: ProviderException) {
    throw mapped(e)
} catch (e: IOException) {
    throw mapped(e)
}

internal fun mapped(error: Exception): GeneralSecurityException {
    val causes = generateSequence<Throwable>(error) { it.cause }.take(MAX_CAUSES).toList()
    return when {
        error is MasterKeyInvalidatedException || error is MasterKeyUnavailableException ->
            error as GeneralSecurityException

        causes.any { it is KeyPermanentlyInvalidatedException } -> MasterKeyInvalidatedException(error)

        // The key works, but this content is not from it.
        causes.any { it is BadPaddingException } && error is GeneralSecurityException -> error

        // UnrecoverableKeyException too: the platform also reports a failed Keystore service with it.
        error !is GeneralSecurityException || causes.any(::isKeystoreFailure) -> MasterKeyUnavailableException(error)

        else -> error
    }
}

private fun isKeystoreFailure(error: Throwable) = error is ProviderException || error is KeyStoreException ||
    error is KeyException || error is UnrecoverableKeyException || error is IllegalBlockSizeException

private const val MAX_CAUSES = 10
