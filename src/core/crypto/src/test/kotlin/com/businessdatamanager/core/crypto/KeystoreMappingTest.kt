package com.businessdatamanager.core.crypto

import java.io.IOException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which platform errors may end in deleting data (claude/features/storage-encryption.md, *Key states*). */
class KeystoreMappingTest {
    @Test
    fun failuresOfTheKeystoreAreNotLostKeys() {
        listOf(
            ProviderException("Keystore operation failed"),
            KeyStoreException("busy"),
            UnrecoverableKeyException("service died"),
            InvalidKeyException("Keystore operation failed"),
            IOException("load failed"),
            GeneralSecurityException(ProviderException())
        ).forEach { assertTrue("$it", mapped(it) is MasterKeyUnavailableException) }
    }

    @Test
    fun damagedContentAndMappedErrorsStayAsTheyAre() {
        val badTag = AEADBadTagException()
        listOf(
            badTag,
            GeneralSecurityException(badTag),
            GeneralSecurityException("too short"),
            MasterKeyInvalidatedException(),
            MasterKeyUnavailableException()
        ).forEach { assertSame(it, mapped(it)) }
    }
}
