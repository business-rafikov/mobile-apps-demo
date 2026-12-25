package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import java.io.File
import java.time.ZoneOffset
import java.util.zip.ZipFile
import net.lingala.zip4j.ZipFile as EncryptedZip
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.enums.AesKeyStrength
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExportFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val source = FakeSource(listOf(CellType.Text to listOf(ExportCell.Text("a"), ExportCell.Text("b"))))
    private val attachments = ExportAttachments { id ->
        val pictures = List(2) { ExportAttachment("photos", "jpg") { byteArrayOf(it.toByte()).inputStream() } }
        val clip = ExportAttachment("audio", "m4a") { byteArrayOf(9).inputStream() }
        if (id == source.ids.last()) pictures + clip else emptyList()
    }

    private fun zip(packaging: ExportPackaging): File =
        folder.newFile().apply { writeBytes(export(source, ExportFormat.CSV, packaging = packaging)) }

    private fun read(zip: ZipFile, name: String) = zip.getInputStream(zip.getEntry(name)).use { it.readBytes() }

    @Test
    fun attachmentsAreNumberedByRecord() {
        ZipFile(zip(ExportPackaging("data.csv", attachments))).use { zip ->
            assertEquals(
                listOf("data.csv", "photos/2-1.jpg", "photos/2-2.jpg", "audio/2-1.m4a"),
                zip.entries().toList().map { it.name }
            )
            assertArrayEquals(export(source, ExportFormat.CSV), read(zip, "data.csv"))
            assertArrayEquals(byteArrayOf(1), read(zip, "photos/2-2.jpg"))
        }
    }

    @Test
    fun aPasswordEncryptsEveryEntryWithAes256() {
        val file = zip(ExportPackaging("data.csv", attachments, "correct horse".toCharArray()))
        EncryptedZip(file, "correct horse".toCharArray()).use { zip ->
            assertEquals(4, zip.fileHeaders.size)
            zip.fileHeaders.forEach {
                assertTrue(it.isEncrypted)
                assertEquals(AesKeyStrength.KEY_STRENGTH_256, it.aesExtraDataRecord.aesKeyStrength)
                assertTrue(it.isFileNameUTF8Encoded)
            }
            val data = zip.getInputStream(zip.getFileHeader("data.csv")).use { it.readBytes() }
            assertArrayEquals(export(source, ExportFormat.CSV), data)
        }
        EncryptedZip(file, "wrong horse".toCharArray()).use { zip ->
            assertThrows(ZipException::class.java) { zip.getInputStream(zip.getFileHeader("data.csv")) }
        }
    }

    @Test
    fun fileNamesHoldNoUserData() {
        val name = ExportFileName.of("My App é", CREATED, ZoneOffset.UTC, 12, ExportFormat.XLSX.extension)
        assertEquals("MyApp_20261223-090000_12records.xlsx", name)
    }
}
