package com.businessdatamanager.core.diagnostics

import java.security.GeneralSecurityException
import java.time.Instant

internal val testEnvironment = DiagnosticsEnvironment(
    versionName = "1.0.0-master.0",
    versionCode = 100000L,
    domainId = "master",
    apiLevel = 34,
    manufacturer = "Acme\tPhones",
    model = "X1",
    languageTag = "de-DE",
    regionCode = "DE",
    storageEncrypted = false
)

internal val testNow: Instant = Instant.parse("2026-10-01T12:00:00Z")

/** Stands for real encryption: unreadable, and it recognizes what it did not write. */
internal object XorCipher : LogCipher {
    override fun encrypt(plain: ByteArray) = byteArrayOf(MARK) + plain.map { (it.toInt() xor KEY).toByte() }

    override fun decrypt(encrypted: ByteArray): ByteArray {
        if (encrypted.firstOrNull() != MARK) throw GeneralSecurityException()
        return encrypted.drop(1).map { (it.toInt() xor KEY).toByte() }.toByteArray()
    }

    private const val MARK: Byte = 1
    private const val KEY = 0x55
}
