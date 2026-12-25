package com.businessdatamanager.core.settings

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow

/** Settings → Security → "Auto-lock after": how long the app may be in the background before it locks. */
enum class AutoLock(val delay: Duration) {
    IMMEDIATELY(Duration.ZERO),
    ONE_MINUTE(1.minutes),
    FIVE_MINUTES(5.minutes),
    FIFTEEN_MINUTES(15.minutes),
    THIRTY_MINUTES(30.minutes)
}

/**
 * The Security section of claude/features/settings.md without the export switches, which [ExportSettings] holds.
 *
 * @property encryptBackups "Encrypt backups"; always off while encryption is not allowed
 * @property isReadable `false` = the stored settings cannot be read now, so nobody knows which protection the user
 *   chose: the app locks and nothing is written unprotected
 * @property wereReset the stored settings were damaged and replaced, and the user has not confirmed the message about
 *   it
 */
data class SecuritySettings(
    val allowEncryption: Boolean = false,
    val encryptStoredData: Boolean = false,
    val encryptBackups: Boolean = false,
    val appLock: Boolean = false,
    val autoLock: AutoLock = AutoLock.ONE_MINUTE,
    val isReadable: Boolean = true,
    val wereReset: Boolean = false
) {
    /** The app locks at its start and after a time in the background. */
    val locksApp: Boolean get() = appLock || !isReadable
}

interface SecuritySettingsRepository {
    val securitySettings: Flow<SecuritySettings>

    /** @throws IllegalStateException when turning it on while encryption is not allowed */
    suspend fun setEncryptBackups(enabled: Boolean)

    suspend fun setAppLock(enabled: Boolean)

    suspend fun setAutoLock(value: AutoLock)

    /** The user has read that the settings were reset ([SecuritySettings.wereReset]). */
    suspend fun confirmReset()

    /**
     * Turns "Allow encryption" off with every setting below it. The caller has already decrypted the stored data
     * (claude/features/storage-encryption.md, *Allow encryption*).
     */
    suspend fun disallowEncryption()
}
