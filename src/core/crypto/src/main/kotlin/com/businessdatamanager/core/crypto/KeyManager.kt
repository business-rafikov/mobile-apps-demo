package com.businessdatamanager.core.crypto

import com.businessdatamanager.core.diagnostics.Diagnostics
import com.google.crypto.tink.Aead
import com.google.crypto.tink.StreamingAead
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A key was requested while the keys are not [KeyState.READY]. */
class KeyUnavailableException(val state: KeyState) : IllegalStateException()

/**
 * Owns the app's keys (`claude/features/storage-encryption.md`, *Key management*): a random 256-bit data key (the
 * SQLCipher passphrase of both databases), a Tink `StreamingAead` keyset for photo and audio files and a Tink AEAD
 * keyset for secrets in DataStore. All three are stored wrapped by the Keystore [MasterKey] in [KeyFiles], with
 * associated data naming their purpose. Keys exist only after the user allowed encryption
 * (claude/features/storage-encryption.md, *Allow encryption*).
 *
 * All functions run on [ioDispatcher] and are serialized. Failures never crash: they end in [KeyState.INVALIDATED]
 * or [KeyState.CORRUPT], which [state] reports for the recovery screen, or in [KeyState.UNAVAILABLE], and a
 * diagnostics entry with a code only.
 */
@Suppress("TooManyFunctions") // The operations on the keys and the check they all begin with.
class KeyManager internal constructor(
    private val masterKey: MasterKey,
    private val files: KeyFiles,
    private val consent: EncryptionConsent,
    private val diagnostics: Diagnostics,
    private val ioDispatcher: CoroutineDispatcher,
    private val random: SecureRandom = SecureRandom()
) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow<KeyState?>(null)
    private var keys: Keys? = null

    /** The last known state; `null` until the first [refresh]. */
    val state: StateFlow<KeyState?> = mutableState.asStateFlow()

    /** Checks the keys (loading them when they exist) and publishes the result. Call on app start. */
    suspend fun refresh(): KeyState = locked { evaluate() }

    /**
     * Creates all keys. Does nothing when they are already [KeyState.READY].
     *
     * @throws EncryptionNotAllowedException while "Allow encryption" is off
     * @throws KeyUnavailableException when the keys need recovery: [deleteKeys] first (only after the user chose to
     *   reset or restore), or when the Keystore cannot create them now
     */
    suspend fun generateKeys(): Unit = locked {
        if (!consent.isEncryptionAllowed()) throw EncryptionNotAllowedException()
        when (val current = evaluate()) {
            KeyState.READY -> Unit

            KeyState.NONE -> {
                try {
                    masterKey.create()
                    WrappedKeys.create(files, masterKey.aead(), random)
                } catch (e: GeneralSecurityException) {
                    diagnostics.report(e, ERROR_CREATE, CONTEXT_CREATE)
                    throw KeyUnavailableException(KeyState.UNAVAILABLE)
                }
                val created = evaluate()
                if (created != KeyState.READY) throw KeyUnavailableException(created)
            }

            else -> throw KeyUnavailableException(current)
        }
    }

    /** A copy of the data key; the caller clears it after use. */
    suspend fun dataKey(): ByteArray = locked { ready().dataKey.copyOf() }

    suspend fun streamingAead(): StreamingAead = locked { ready().files }

    suspend fun secretsAead(): Aead = locked { ready().secrets }

    /** Deletes all keys and the master key. Data encrypted with them can never be read again. */
    suspend fun deleteKeys(): Unit = locked {
        clear()
        mutableState.value = KeyState.NONE
    }

    private fun evaluate(): KeyState {
        files.sweepTemp()
        val state = when {
            !files.exists(KeyFiles.COMPLETE) -> withoutMarker()
            keys != null -> KeyState.READY
            else -> loadWithMasterKey()
        }
        mutableState.value = state
        return state
    }

    /**
     * Without the marker, the generation was interrupted, or the marker was lost while data is encrypted. Keys that
     * work are kept, and so are those the Keystore cannot answer for now. Others can decrypt nothing and are discarded.
     */
    private fun withoutMarker(): KeyState {
        val state = if (files.hasAllKeys()) loadWithMasterKey() else KeyState.NONE
        return when (state) {
            KeyState.READY -> state.also { restoreMarker() }

            KeyState.UNAVAILABLE -> state

            else -> {
                if (files.anyExists() || masterKeyExists() != false) clear()
                KeyState.NONE
            }
        }
    }

    private fun restoreMarker() = try {
        files.write(KeyFiles.COMPLETE, ByteArray(0))
    } catch (e: IOException) {
        // The keys work without it; the next check tries again.
        diagnostics.report(e, ERROR_CREATE, CONTEXT_LOAD)
    }

    private fun loadWithMasterKey(): KeyState = when (masterKeyExists()) {
        null -> KeyState.UNAVAILABLE

        false -> {
            diagnostics.event(EVENT_MASTER_KEY_MISSING)
            KeyState.INVALIDATED
        }

        true -> load()
    }

    /** `null` when the Keystore does not answer. */
    private fun masterKeyExists(): Boolean? = try {
        masterKey.exists()
    } catch (e: GeneralSecurityException) {
        diagnostics.report(e, ERROR_UNAVAILABLE, CONTEXT_LOAD)
        null
    }

    private fun load(): KeyState = try {
        keys = WrappedKeys.load(files, masterKey.aead())
        KeyState.READY
    } catch (e: MasterKeyInvalidatedException) {
        diagnostics.report(e, ERROR_INVALIDATED, CONTEXT_LOAD)
        KeyState.INVALIDATED
    } catch (e: MasterKeyUnavailableException) {
        diagnostics.report(e, ERROR_UNAVAILABLE, CONTEXT_LOAD)
        KeyState.UNAVAILABLE
    } catch (e: GeneralSecurityException) {
        diagnostics.report(e, ERROR_CORRUPT, CONTEXT_LOAD)
        KeyState.CORRUPT
    }

    private fun ready(): Keys = keys ?: evaluate().let { keys ?: throw KeyUnavailableException(it) }

    private fun clear() {
        keys?.dataKey?.fill(0)
        keys = null
        files.deleteAll()
        try {
            masterKey.delete()
        } catch (e: GeneralSecurityException) {
            // Without its files it protects nothing; the next check deletes it.
            diagnostics.report(e, ERROR_UNAVAILABLE, CONTEXT_DELETE)
        }
    }

    private suspend fun <T> locked(block: suspend () -> T): T = withContext(ioDispatcher) { mutex.withLock { block() } }

    internal companion object {
        const val DATA_KEY_BYTES = WrappedKeys.DATA_KEY_BYTES

        const val EVENT_MASTER_KEY_MISSING = "crypto.master_key.missing"
        const val ERROR_INVALIDATED = "crypto.key.invalidated"
        const val ERROR_CORRUPT = "crypto.keyset.corrupt"
        const val ERROR_UNAVAILABLE = "crypto.key.unavailable"
        const val ERROR_CREATE = "crypto.key.create_failed"
        const val CONTEXT_LOAD = "crypto.keys.load"
        const val CONTEXT_CREATE = "crypto.keys.create"
        const val CONTEXT_DELETE = "crypto.keys.delete"
    }
}
