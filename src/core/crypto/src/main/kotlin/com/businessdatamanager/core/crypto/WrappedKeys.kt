package com.businessdatamanager.core.crypto

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.Parameters
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.security.GeneralSecurityException
import java.security.SecureRandom

/** The unwrapped keys, held in memory only while they are [KeyState.READY]. */
internal class Keys(val dataKey: ByteArray, val files: StreamingAead, val secrets: Aead)

/**
 * Writes and reads the wrapped keys in [KeyFiles] (`claude/features/storage-encryption.md`, *Key files*). Each file is
 * encrypted with the master key's AEAD and bound to its purpose by its associated data.
 */
internal object WrappedKeys {
    const val DATA_KEY_BYTES = 32

    val AD_DATA_KEY = "bdm.crypto.data_key.v1".toByteArray()
    val AD_FILES = "bdm.crypto.files_keyset.v1".toByteArray()
    val AD_SECRETS = "bdm.crypto.secrets_keyset.v1".toByteArray()

    private val CONFIG = RegistryConfiguration.get()

    init {
        AeadConfig.register()
        StreamingAeadConfig.register()
    }

    /** Creates all keys; the [KeyFiles.COMPLETE] marker is written last. */
    fun create(files: KeyFiles, wrap: Aead, random: SecureRandom) {
        val dataKey = ByteArray(DATA_KEY_BYTES).also(random::nextBytes)
        try {
            files.write(KeyFiles.DATA_KEY, wrap.encrypt(dataKey, AD_DATA_KEY))
        } finally {
            dataKey.fill(0)
        }
        files.write(
            KeyFiles.FILES_KEYSET,
            newKeyset(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB, wrap, AD_FILES)
        )
        files.write(KeyFiles.SECRETS_KEYSET, newKeyset(PredefinedAeadParameters.AES256_GCM, wrap, AD_SECRETS))
        files.write(KeyFiles.COMPLETE, ByteArray(0))
    }

    /** @throws GeneralSecurityException when a file is missing, damaged or does not unwrap */
    fun load(files: KeyFiles, wrap: Aead): Keys = Keys(
        dataKey = wrap.decrypt(read(files, KeyFiles.DATA_KEY), AD_DATA_KEY),
        files = parse(files, KeyFiles.FILES_KEYSET, wrap, AD_FILES).getPrimitive(CONFIG, StreamingAead::class.java),
        secrets = parse(files, KeyFiles.SECRETS_KEYSET, wrap, AD_SECRETS).getPrimitive(CONFIG, Aead::class.java)
    )

    private fun newKeyset(parameters: Parameters, wrap: Aead, associatedData: ByteArray): ByteArray =
        TinkProtoKeysetFormat.serializeEncryptedKeyset(KeysetHandle.generateNew(parameters), wrap, associatedData)

    private fun parse(files: KeyFiles, name: String, wrap: Aead, associatedData: ByteArray): KeysetHandle =
        TinkProtoKeysetFormat.parseEncryptedKeyset(read(files, name), wrap, associatedData)

    private fun read(files: KeyFiles, name: String): ByteArray =
        files.read(name) ?: throw GeneralSecurityException("missing key file")
}
