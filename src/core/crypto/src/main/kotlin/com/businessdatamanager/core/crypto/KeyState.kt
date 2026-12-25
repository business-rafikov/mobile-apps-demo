package com.businessdatamanager.core.crypto

/** The state of the app's keys (`claude/features/storage-encryption.md`, *Key states*). */
enum class KeyState {
    /** No keys: encryption has never been turned on, or was turned off. The normal state by default. */
    NONE,

    /** All keys exist and can be unwrapped. */
    READY,

    /**
     * The Keystore master key is gone or permanently invalidated (e.g., the secure hardware was reset or failed),
     * while wrapped keys still exist. Encrypted data cannot be read anymore: the recovery screen offers restore or
     * reset.
     */
    INVALIDATED,

    /** A wrapped key is missing, damaged or fails to unwrap. Handled like [INVALIDATED]. */
    CORRUPT,

    /** The Keystore failed without saying that the keys are lost: a later try may work, so nothing is deleted. */
    UNAVAILABLE;

    /** The recovery screen must be shown. */
    val needsRecovery: Boolean get() = this == INVALIDATED || this == CORRUPT
}

/** The master key cannot be used anymore. Thrown by [MasterKey] implementations instead of platform exceptions. */
class MasterKeyInvalidatedException(cause: Throwable? = null) : java.security.GeneralSecurityException(cause)

/** The Keystore failed for now. Thrown by [MasterKey] implementations instead of platform exceptions. */
class MasterKeyUnavailableException(cause: Throwable? = null) : java.security.GeneralSecurityException(cause)

/**
 * Key generation was refused because "Allow encryption" is off (claude/features/storage-encryption.md, *Allow
 * encryption*).
 */
class EncryptionNotAllowedException : IllegalStateException()

/**
 * Whether the user has turned on Settings → Security → "Allow encryption" and confirmed it
 * (claude/features/storage-encryption.md, *Allow encryption*). Implemented by
 * the settings layer. [KeyManager.generateKeys] checks it, as a second line of defence behind the UI.
 */
fun interface EncryptionConsent {
    suspend fun isEncryptionAllowed(): Boolean
}
