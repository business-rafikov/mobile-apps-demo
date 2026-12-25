package com.businessdatamanager.core.diagnostics

import java.security.GeneralSecurityException

/** Encrypts the stored log; implemented with the app's keys outside this module. */
interface LogCipher {
    /** @throws GeneralSecurityException when the keys cannot be used */
    fun encrypt(plain: ByteArray): ByteArray

    /** @throws GeneralSecurityException for damaged content and content of other keys */
    fun decrypt(encrypted: ByteArray): ByteArray
}

/**
 * How the log is stored (claude/main/robustness.md, *Local diagnostics log*).
 *
 * @property encrypted whether storage encryption is on; `null` = not known (yet)
 * @property cipher `null` = the keys cannot be used (yet)
 */
data class LogProtection(val encrypted: Boolean?, val cipher: LogCipher?) {
    companion object {
        val UNKNOWN = LogProtection(encrypted = null, cipher = null)
    }
}

/** Never reports to [Diagnostics] itself: that would end in a loop. */
fun interface LogProtectionProvider {
    suspend fun current(): LogProtection
}
