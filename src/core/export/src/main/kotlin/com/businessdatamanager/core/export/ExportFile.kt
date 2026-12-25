package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.record.RecordId
import java.io.FilterOutputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.AesVersion
import net.lingala.zip4j.model.enums.EncryptionMethod

/**
 * A ZIP around the data file, for photos and clips, a password or both.
 *
 * @property dataFileName the data file's ASCII name inside the ZIP ([ExportFileName])
 * @property attachments `null` = none are included
 * @property password encrypts every entry; the caller clears it afterwards
 */
class ExportPackaging(
    val dataFileName: String,
    val attachments: ExportAttachments? = null,
    val password: CharArray? = null
) {
    init {
        require(password == null || password.isNotEmpty()) { "empty password" }
    }
}

/** Writes export files (`claude/features/export.md`): the data in its format, in a ZIP when asked for. */
class ExportFile(private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    /**
     * Streams the selected records into [out], which stays open. Nothing is written to temporary files.
     *
     * @param packaging `null` = the data file alone
     * @return the number of exported records
     */
    suspend fun write(
        source: ExportSource,
        selection: RecordSelection,
        format: ExportFormat,
        options: ExportOptions,
        packaging: ExportPackaging?,
        out: OutputStream
    ): Int = withContext(dispatcher) {
        val document = source.document(selection, format, options)
        val writer = format.writer
        val ids = if (packaging == null) writer.write(document, out) else zip(document, writer, packaging, out)
        out.flush()
        ids.size
    }

    private suspend fun zip(
        document: ExportDocument,
        writer: ExportWriter,
        packaging: ExportPackaging,
        out: OutputStream
    ): List<RecordId> = ZipOutputStream(KeepOpen(out), packaging.password).use { zip ->
        val isEncrypted = packaging.password != null
        zip.putNextEntry(zipEntry(packaging.dataFileName, isEncrypted))
        val ids = writer.write(document, zip)
        zip.closeEntry()
        packaging.attachments?.let { attachments ->
            ids.forEachIndexed { index, id -> zip.add(attachments.of(id), index + 1, isEncrypted) }
        }
        ids
    }

    /** `photos/<number of the record in the file>-<number of the photo>.<ext>`, and the same for `audio/`. */
    private suspend fun ZipOutputStream.add(attachments: List<ExportAttachment>, record: Int, isEncrypted: Boolean) {
        attachments.groupBy { it.folder }.forEach { (folder, files) ->
            files.forEachIndexed { index, file ->
                currentCoroutineContext().ensureActive()
                putNextEntry(zipEntry("$folder/$record-${index + 1}.${file.extension}", isEncrypted))
                file.open().use { it.copyTo(this) }
                closeEntry()
            }
        }
    }

    private val ExportFormat.writer: ExportWriter
        get() = when (this) {
            ExportFormat.XLSX -> XlsxWriter
            ExportFormat.CSV -> CsvWriter
            ExportFormat.TXT -> TxtWriter
        }
}

internal fun zipEntry(name: String, isEncrypted: Boolean) = ZipParameters().apply {
    fileNameInZip = name
    if (isEncrypted) {
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        aesVersion = AesVersion.TWO
    }
}

/** Closing the ZIP writes its directory, but leaves the target open. */
internal class KeepOpen(private val target: OutputStream) : FilterOutputStream(target) {
    override fun write(b: ByteArray, off: Int, len: Int) = target.write(b, off, len)

    override fun close() = flush()
}
