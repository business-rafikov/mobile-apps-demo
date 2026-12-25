package com.businessdatamanager.core.data.storage

import com.google.crypto.tink.StreamingAead
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

/** Photo and audio files (`claude/features/capture.md`): `filesDir/<directory>/<ownerId>/<fileName>`. */
internal enum class AttachmentKind(val directory: String) {
    PHOTO("photos"),
    AUDIO("audio")
}

/** The file of one `photos` or `audio` row, as it lies on disk. */
internal data class StoredAttachment(
    val kind: AttachmentKind,
    val id: String,
    val ownerId: String,
    val fileName: String,
    val encrypted: Boolean
)

/**
 * Stores attachment files, encrypted with Tink `StreamingAead` when storage encryption is on. The associated data is
 * the attachment's ID, so a file cannot be swapped for another one (`claude/features/storage-encryption.md`).
 */
internal class AttachmentFiles(private val root: File, private val streamingAead: suspend () -> StreamingAead) {
    /** The folders of all attachment kinds. */
    fun roots(): List<File> = AttachmentKind.entries.map { root.resolve(it.directory) }

    fun file(kind: AttachmentKind, ownerId: String, fileName: String): File =
        root.resolve(kind.directory).resolve(ownerId).resolve(fileName)

    /**
     * Stores the content of [source] atomically (temp file, `fsync`, rename) as the file of [attachment].
     *
     * @param encrypt whether the file is encrypted, whatever the row says
     */
    suspend fun store(
        attachment: StoredAttachment,
        encrypt: Boolean = attachment.encrypted,
        source: suspend () -> InputStream
    ) = write(file(attachment.kind, attachment.ownerId, attachment.fileName), attachment.id, encrypt, source)

    /** Copies one attachment to the same place below the root of [target], encrypted there or not. */
    suspend fun copyTo(target: AttachmentFiles, attachment: StoredAttachment, encrypt: Boolean) = with(attachment) {
        target.write(target.file(kind, ownerId, fileName), id, encrypt) { open(kind, ownerId, fileName, id, encrypted) }
    }

    private suspend fun write(target: File, id: String, encrypt: Boolean, source: suspend () -> InputStream) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}$TEMP_SUFFIX")
        try {
            FileOutputStream(temp).use { out ->
                source().use { input ->
                    if (encrypt) streamingAead().encrypt(input, out, ad(id)) else input.copyTo(out)
                }
                out.fd.sync()
            }
            if (!temp.renameTo(target)) throw IOException("rename failed")
        } finally {
            temp.delete()
        }
    }

    /** A stream of the plain content; the caller closes it. */
    suspend fun open(
        kind: AttachmentKind,
        ownerId: String,
        fileName: String,
        id: String,
        encrypted: Boolean
    ): InputStream {
        val input = FileInputStream(file(kind, ownerId, fileName))
        return if (encrypted) streamingAead().newDecryptingStream(input, ad(id)) else input
    }

    /**
     * The plain content with random access, for playback (`claude/features/capture.md`, *Playback*): encrypted files
     * are decrypted segment by segment, never to a plaintext file. The caller closes it.
     */
    suspend fun openSeekable(
        kind: AttachmentKind,
        ownerId: String,
        fileName: String,
        id: String,
        encrypted: Boolean
    ): SeekableByteChannel {
        val channel = FileInputStream(file(kind, ownerId, fileName)).channel
        if (!encrypted) return channel
        // Tink's channel knows its plaintext size only after a first read; MediaPlayer asks for the size first.
        return streamingAead().newSeekableDecryptingChannel(channel, ad(id)).apply {
            read(ByteBuffer.allocate(1))
            position(0)
        }
    }

    fun delete(kind: AttachmentKind, ownerId: String, fileName: String) {
        val target = file(kind, ownerId, fileName)
        target.delete()
        target.parentFile?.takeIf { it.list().isNullOrEmpty() }?.delete()
    }

    /** Every file of [kind], with its owner folder name. */
    fun listAll(kind: AttachmentKind): List<Pair<String, File>> =
        root.resolve(kind.directory).listFiles().orEmpty().filter { it.isDirectory }.flatMap { dir ->
            dir.listFiles().orEmpty().filter { it.isFile }.map { dir.name to it }
        }

    fun deleteAll(kind: AttachmentKind) {
        root.resolve(kind.directory).deleteRecursively()
    }

    fun deleteEmptyFolders(kind: AttachmentKind) {
        root.resolve(kind.directory).listFiles().orEmpty()
            .filter { it.isDirectory && it.list().isNullOrEmpty() }
            .forEach { it.delete() }
    }

    companion object {
        const val TEMP_SUFFIX = ".tmp"

        fun ad(id: String): ByteArray = "bdm.attachment.v1:$id".toByteArray()
    }
}

/** Closing the encrypting stream writes the last segment; it must not close [out] before the sync. */
private fun StreamingAead.encrypt(input: InputStream, out: OutputStream, ad: ByteArray) {
    newEncryptingStream(KeepOpen(out), ad).use { input.copyTo(it) }
}

private class KeepOpen(private val out: OutputStream) : OutputStream() {
    override fun write(b: Int) = out.write(b)

    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)

    override fun flush() = out.flush()

    override fun close() = out.flush()
}
