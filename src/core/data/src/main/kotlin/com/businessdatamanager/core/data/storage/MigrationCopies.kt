package com.businessdatamanager.core.data.storage

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Where the migration reads and writes. All folders are on the same volume, so a rename is atomic. */
internal class MigrationFiles(
    /** The database files that follow the storage encryption. */
    val databases: List<File>,
    /** The one of [databases] that knows the attachments. */
    val commonDatabase: File,
    val attachments: AttachmentFiles,
    val attachmentCopies: AttachmentFiles,
    val databaseCopies: File,
    val freeBytes: () -> Long
)

/** The encrypted or decrypted copies of all stored files, until they replace the originals. */
internal class MigrationCopies(
    private val files: MigrationFiles,
    private val copier: DatabaseCopier,
    private val keys: MigrationKeys
) {
    /** Space to free before [create] can run; 0 or less = enough. */
    fun missingBytes(): Long = size() + MARGIN - files.freeBytes()

    /** Writes and checks a copy of everything. The originals are only read. */
    suspend fun create(encrypt: Boolean, onPercent: (Long) -> Unit) {
        val key = keys.dataKey()
        try {
            copyAll(key.takeUnless { encrypt }, key.takeIf { encrypt }, Work(size(), onPercent))
        } finally {
            key.fill(0)
        }
    }

    /** Every step leaves a state from which the whole function can run again. */
    fun replaceOriginals() {
        files.databases.forEach { original ->
            replace(copyOf(original), original) { original.withLogs().forEach { it.delete() } }
        }
        files.attachmentCopies.roots().zip(files.attachments.roots()).forEach { (copy, original) ->
            replace(copy, original) { original.deleteRecursively() }
        }
    }

    fun delete() {
        files.databaseCopies.deleteRecursively()
        files.attachmentCopies.roots().forEach { it.deleteRecursively() }
    }

    private suspend fun copyAll(sourceKey: ByteArray?, targetKey: ByteArray?, work: Work) {
        val encrypt = targetKey != null
        val databases = files.databases.filter { it.exists() }
        files.databaseCopies.mkdirs()
        databases.forEach { database ->
            currentCoroutineContext().ensureActive()
            copier.copy(database, sourceKey, copyOf(database), targetKey)
            work.add(database.sizeWithLogs())
        }
        // An empty folder replaces one that holds only files without a row.
        files.attachmentCopies.roots().forEach { it.mkdirs() }
        if (files.commonDatabase in databases) {
            val common = copyOf(files.commonDatabase)
            copyAttachments(copier.attachments(common, targetKey), encrypt, work)
            copier.markAttachments(common, targetKey, encrypt)
        }
        databases.forEach { sync(copyOf(it)) }
        (files.attachmentCopies.roots() + files.databaseCopies).forEach { sync(it) }
    }

    private suspend fun copyAttachments(attachments: List<StoredAttachment>, encrypt: Boolean, work: Work) {
        // A row whose file is already gone stays as it is.
        val present = attachments.filter { files.attachments.fileOf(it).exists() }
        present.forEach { attachment ->
            currentCoroutineContext().ensureActive()
            files.attachments.copyTo(files.attachmentCopies, attachment, encrypt)
            val copied = files.attachmentCopies.digest(attachment.copy(encrypted = encrypt))
            if (!files.attachments.digest(attachment).contentEquals(copied)) throw IOException("damaged copy")
            work.add(files.attachments.fileOf(attachment).length())
        }
        if (present.any { !files.attachmentCopies.fileOf(it).exists() }) throw IOException("incomplete copy")
    }

    private fun copyOf(database: File): File = files.databaseCopies.resolve(database.name)

    private fun size(): Long =
        files.databases.sumOf { it.sizeWithLogs() } + files.attachments.roots().sumOf { it.size() }

    /** @property total bytes to copy */
    private class Work(private val total: Long, private val onPercent: (Long) -> Unit) {
        private var done = 0L

        init {
            add(0)
        }

        fun add(bytes: Long) {
            done += bytes
            onPercent(if (total == 0L) FULL else done * FULL / total)
        }
    }

    internal companion object {
        /** Free space left for the logs of the databases. */
        const val MARGIN = 20L * 1024 * 1024
        private const val FULL = 100L
    }
}

private val LOGS = listOf("-wal", "-shm", "-journal")

private fun File.withLogs(): List<File> = listOf(this) + LOGS.map { File("$path$it") }

private fun File.sizeWithLogs(): Long = withLogs().sumOf { it.length() }

private fun File.size(): Long = walk().filter { it.isFile }.sumOf { it.length() }

private fun AttachmentFiles.fileOf(attachment: StoredAttachment): File =
    file(attachment.kind, attachment.ownerId, attachment.fileName)

private suspend fun AttachmentFiles.digest(attachment: StoredAttachment): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    with(attachment) { open(kind, ownerId, fileName, id, encrypted) }.use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        generateSequence { input.read(buffer).takeIf { it >= 0 } }.forEach { digest.update(buffer, 0, it) }
    }
    return digest.digest()
}

/** A copy that no longer exists has already replaced its original. */
private fun replace(copy: File, original: File, deleteOriginal: () -> Unit) {
    if (!copy.exists()) return
    deleteOriginal()
    if (!copy.renameTo(original)) throw IOException("rename failed")
    original.parentFile?.let(::sync)
}

/** Also for folders, so that a rename survives a power loss. */
private fun sync(file: File) {
    FileChannel.open(file.toPath(), StandardOpenOption.READ).use { it.force(true) }
}
