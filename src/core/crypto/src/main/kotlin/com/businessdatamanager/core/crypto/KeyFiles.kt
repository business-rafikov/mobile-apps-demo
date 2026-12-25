package com.businessdatamanager.core.crypto

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * The wrapped key files in one private directory under `noBackupFilesDir`, so they are never part of any backup
 * (`claude/features/storage-encryption.md`, *Key files*). Every file holds key material encrypted with the master key,
 * never a plaintext key.
 */
internal class KeyFiles(private val directory: File) {
    fun read(name: String): ByteArray? = directory.resolve(name).takeIf { it.isFile }?.readBytes()

    fun exists(name: String): Boolean = directory.resolve(name).isFile

    fun anyExists(): Boolean = NAMES.any(::exists)

    /** All keys are there; whether they can be unwrapped is another question. */
    fun hasAllKeys(): Boolean = (NAMES - COMPLETE).all(::exists)

    /**
     * Writes atomically: a crash leaves either the old or the new content, never a partial file. The folder is synced
     * too, so that a power loss cannot undo the rename of a key that already protects data.
     */
    fun write(name: String, bytes: ByteArray) {
        directory.mkdirs()
        val target = directory.resolve(name)
        val temp = directory.resolve("$name$TEMP_SUFFIX")
        FileOutputStream(temp).use {
            it.write(bytes)
            it.fd.sync()
        }
        if (!temp.renameTo(target)) throw IOException("rename failed")
        FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) }
    }

    /** The marker goes first: an interrupted deletion leaves no keys that look complete but are not. */
    fun deleteAll() {
        directory.resolve(COMPLETE).delete()
        directory.listFiles()?.forEach { it.delete() }
    }

    /** Removes temp files left by an interrupted [write]. */
    fun sweepTemp() {
        directory.listFiles { file -> file.name.endsWith(TEMP_SUFFIX) }?.forEach { it.delete() }
    }

    companion object {
        const val DATA_KEY = "data_key.bin"
        const val FILES_KEYSET = "files_keyset.bin"
        const val SECRETS_KEYSET = "secrets_keyset.bin"

        /** Empty marker written after all keys: without it, the generation may have been interrupted. */
        const val COMPLETE = "keys.complete"
        val NAMES = listOf(DATA_KEY, FILES_KEYSET, SECRETS_KEYSET, COMPLETE)

        private const val TEMP_SUFFIX = ".tmp"
    }
}
