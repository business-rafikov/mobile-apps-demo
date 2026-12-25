package com.businessdatamanager.core.export.backup

import android.util.JsonReader
import android.util.JsonWriter
import android.util.MalformedJsonException
import com.businessdatamanager.core.data.BackupReader
import com.businessdatamanager.core.export.KeepOpen
import com.businessdatamanager.core.export.zipEntry
import com.businessdatamanager.core.model.record.RestoredTimes
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.enums.EncryptionMethod

/**
 * What a backup says about itself.
 *
 * @property domainId the app it belongs to
 * @property commonVersion of the dump of the common tables
 * @property domainVersion of the dump of the domain's items
 */
internal data class BackupManifest(
    val domainId: String,
    val commonVersion: Int,
    val domainVersion: Int,
    val createdAt: Instant
) {
    fun write(output: OutputStream) {
        val writer = JsonWriter(OutputStreamWriter(output, Charsets.UTF_8))
        writer.beginObject()
        writer.name(DOMAIN).value(domainId)
        writer.name(COMMON).value(commonVersion.toLong())
        writer.name(ITEMS).value(domainVersion.toLong())
        writer.name(CREATED).value(createdAt.toEpochMilli())
        writer.endObject().flush()
    }

    companion object {
        private const val DOMAIN = "domain"
        private const val COMMON = "common_version"
        private const val ITEMS = "domain_version"
        private const val CREATED = "created_at"

        /**
         * Entries of a newer version are ignored, so that it is recognized as newer.
         *
         * @throws IllegalArgumentException when it is not a manifest
         */
        fun read(input: InputStream): BackupManifest {
            val texts = HashMap<String, String>()
            try {
                val reader = JsonReader(input.reader())
                reader.beginObject()
                while (reader.hasNext()) {
                    val name = reader.nextName()
                    if (name in setOf(DOMAIN, COMMON, ITEMS, CREATED)) {
                        texts[name] = reader.nextString()
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endObject()
            } catch (e: IllegalStateException) {
                throw IllegalArgumentException("Malformed manifest", e)
            } catch (e: IOException) {
                val isMalformed = e is MalformedJsonException || e is EOFException
                throw if (isMalformed) IllegalArgumentException("Malformed manifest", e) else e
            }
            fun text(name: String) = requireNotNull(texts[name]) { "$name missing in the manifest" }
            return BackupManifest(
                domainId = text(DOMAIN),
                commonVersion = text(COMMON).toInt().also { require(it > 0) { COMMON } },
                domainVersion = text(ITEMS).toInt().also { require(it > 0) { ITEMS } },
                createdAt = RestoredTimes.of(text(CREATED).toLong())
            )
        }
    }
}

/** The files of a backup's ZIP; photos and clips are in one folder per kind. */
internal object BackupEntries {
    const val MANIFEST = "manifest.json"
    const val COMMON = "common.json"
    const val ITEMS = "items.json"
}

/** Writes the ZIP into [out], which stays open. */
internal class BackupArchiveWriter(out: OutputStream, private val password: CharArray?) : Closeable {
    private val zip = ZipOutputStream(KeepOpen(out), password)

    suspend fun entry(name: String, write: suspend (OutputStream) -> Unit) {
        zip.putNextEntry(zipEntry(name, isEncrypted = password != null))
        write(zip)
        zip.closeEntry()
    }

    override fun close() = zip.close()
}

/** The password does not open the backup. */
internal class WrongPasswordException : IOException()

/**
 * An existing backup. Its files are either all encrypted with AES or all plain: a mixed one was changed by someone who
 * may not know the password.
 *
 * @throws IllegalArgumentException when [file] is not a ZIP or a mixed one
 */
internal class BackupArchive(private val file: File) : BackupReader {
    private val headers = ZipFile(file).use { zip ->
        require(zip.isValidZipFile) { "Not a ZIP" }
        try {
            zip.fileHeaders.associateBy { it.fileName }
        } catch (e: ZipException) {
            throw IllegalArgumentException("Damaged ZIP", e)
        }
    }

    val isEncrypted: Boolean = headers.values.any { it.isEncrypted }

    init {
        require(!isEncrypted || headers.values.all { it.isEncrypted && it.encryptionMethod == EncryptionMethod.AES }) {
            "Partly encrypted backup"
        }
    }

    var password: CharArray? = null

    /** The unpacked size of all files, as the backup says. */
    val size: Long = totalSize(headers.values.map { it.uncompressedSize })

    /** Lets the caller count what is read. */
    var counting: (InputStream) -> InputStream = { it }

    operator fun contains(entry: String): Boolean = entry in headers

    fun manifest(): BackupManifest = json(BackupEntries.MANIFEST).use(BackupManifest::read)

    fun items(): InputStream = json(BackupEntries.ITEMS)

    override fun dump(): InputStream = json(BackupEntries.COMMON)

    override fun attachment(entry: String): InputStream = open(entry)

    private fun json(entry: String): InputStream = LimitedJson(open(entry))

    private fun open(entry: String): InputStream {
        val header = requireNotNull(headers[entry]) { "$entry missing in the backup" }
        val zip = ZipFile(file, password?.takeIf { header.isEncrypted })
        return try {
            Entry(LimitedSize(counting(zip.getInputStream(header)), header.uncompressedSize), zip)
        } catch (e: ZipException) {
            zip.close()
            if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPasswordException()
            throw e
        }
    }

    /** Closes its ZIP with it; the decryption checks the password only at the first read. */
    private class Entry(private val source: InputStream, private val zip: ZipFile) : InputStream() {
        override fun read(): Int = checked { source.read() }

        override fun read(b: ByteArray, off: Int, len: Int): Int = checked { source.read(b, off, len) }

        override fun close() {
            zip.use { source.close() }
        }

        private inline fun checked(read: () -> Int): Int = try {
            read()
        } catch (e: ZipException) {
            throw if (e.type == ZipException.Type.WRONG_PASSWORD) WrongPasswordException() else e
        }
    }
}
