package com.businessdatamanager.whole

import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.ProviderException
import java.security.Security
import java.security.cert.Certificate
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import org.junit.rules.ExternalResource

/**
 * The Android Keystore of a device on which the app has no key, because the JVM has none at all: the app checks it at
 * every start. Creating keys fails, so whole-app tests run with unencrypted storage only.
 */
internal class EmptyAndroidKeystore : ExternalResource() {
    /** The Keystore service does not answer, as after a crash of the secure hardware's service. */
    var isFailing: Boolean by Companion::isFailing

    override fun before() {
        Security.addProvider(KeystoreProvider())
    }

    override fun after() {
        Security.removeProvider(NAME)
        isFailing = false
    }

    private class KeystoreProvider : Provider(NAME, 1.0, "No keys") {
        init {
            putService(object : Service(this, "KeyStore", NAME, EmptyStore::class.java.name, null, null) {
                override fun newInstance(constructorParameter: Any?): Any = EmptyStore()
            })
        }
    }

    @Suppress("TooManyFunctions") // The functions of the platform's class.
    private class EmptyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String?, password: CharArray?): Key? = null

        override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null

        override fun engineGetCertificate(alias: String?): Certificate? = null

        override fun engineGetCreationDate(alias: String?): Date? = null

        override fun engineSetKeyEntry(
            alias: String?,
            key: Key?,
            password: CharArray?,
            chain: Array<out Certificate>?
        ): Unit = throw UnsupportedOperationException()

        override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<out Certificate>?): Unit =
            throw UnsupportedOperationException()

        override fun engineSetCertificateEntry(alias: String?, cert: Certificate?): Unit =
            throw UnsupportedOperationException()

        override fun engineDeleteEntry(alias: String?) = Unit

        override fun engineAliases(): Enumeration<String> = Collections.emptyEnumeration()

        override fun engineContainsAlias(alias: String?): Boolean =
            if (isFailing) throw ProviderException("Keystore operation failed") else false

        override fun engineSize(): Int = 0

        override fun engineIsKeyEntry(alias: String?): Boolean = false

        override fun engineIsCertificateEntry(alias: String?): Boolean = false

        override fun engineGetCertificateAlias(cert: Certificate?): String? = null

        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit

        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    }

    private companion object {
        const val NAME = "AndroidKeyStore"
        var isFailing = false
    }
}
