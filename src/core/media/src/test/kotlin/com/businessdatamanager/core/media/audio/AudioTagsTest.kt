package com.businessdatamanager.core.media.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The in-house copyright tag reader and MPEG-4 tag writer on generated files (claude/features/capture.md, *Audio*). */
class AudioTagsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun file(bytes: ByteArray): File = folder.newFile().apply { writeBytes(bytes) }

    @Test
    fun id3v23Copyright() {
        val text = byteArrayOf(3) + "© 2026 Sample Label".toByteArray(Charsets.UTF_8)
        val frames = id3Frame("TIT2", byteArrayOf(0) + "Title".toByteArray()) + id3Frame("TCOP", text)
        val tag = "ID3".toByteArray() + byteArrayOf(3, 0, 0) + syncsafe(frames.size) + frames

        assertEquals("© 2026 Sample Label", CopyrightTagReader.read(file(tag + ByteArray(32))))
    }

    @Test
    fun id3WithoutCopyright() {
        val frames = id3Frame("TIT2", byteArrayOf(0) + "Title".toByteArray())
        val tag = "ID3".toByteArray() + byteArrayOf(3, 0, 0) + syncsafe(frames.size) + frames

        assertNull(CopyrightTagReader.read(file(tag)))
    }

    @Test
    fun oggVorbisCopyright() {
        val identification = byteArrayOf(1) + "vorbis".toByteArray() + ByteArray(23)
        val comments = byteArrayOf(3) + "vorbis".toByteArray() +
            vorbisComments("ARTIST=Someone", "copyright=Sample Label") + byteArrayOf(1)
        val ogg = oggPage(identification) + oggPage(comments)

        assertEquals("Sample Label", CopyrightTagReader.read(file(ogg)))
    }

    @Test
    fun oggCommentPacketSpanningPages() {
        val long = "DESCRIPTION=" + "x".repeat(600)
        val comments = "OpusTags".toByteArray() + vorbisComments(long, "COPYRIGHT=Sample Label")
        val head = "OpusHead".toByteArray() + ByteArray(11)
        // The comment packet continues on a second page.
        val firstPart = comments.copyOfRange(0, 255 * 2)
        val rest = comments.copyOfRange(255 * 2, comments.size)
        val ogg = oggPage(head) + oggPage(firstPart, terminated = false) + oggPage(rest)

        assertEquals("Sample Label", CopyrightTagReader.read(file(ogg)))
    }

    @Test
    fun flacCopyright() {
        val streamInfo = byteArrayOf(0, 0, 0, 34) + ByteArray(34)
        val comments = vorbisComments("COPYRIGHT=Sample Label")
        val block = byteArrayOf((0x80 or 4).toByte(), 0, (comments.size shr 8).toByte(), comments.size.toByte())

        assertEquals(
            "Sample Label",
            CopyrightTagReader.read(file("fLaC".toByteArray() + streamInfo + block + comments))
        )
    }

    @Test
    fun damagedOrUnknownFilesHaveNoTag() {
        assertNull(CopyrightTagReader.read(file("ID3".toByteArray() + byteArrayOf(3, 0, 0, 0x7F, 0x7F, 0x7F, 0x7F))))
        assertNull(CopyrightTagReader.read(file("RIFF....WAVE".toByteArray())))
        assertNull(CopyrightTagReader.read(file(ByteArray(0))))
        // More comments than any memory holds, announced by a file of a few bytes.
        val head = "OpusHead".toByteArray() + ByteArray(11)
        listOf(Int.MAX_VALUE, -1).forEach { count ->
            val comments = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(0).putInt(count).array()
            assertNull(
                CopyrightTagReader.read(file(oggPage(head) + oggPage("OpusTags".toByteArray() + comments)))
            )
        }
    }

    @Test
    fun mp4TagsAreWrittenAndReadBackWithMediaAfterMoov() {
        val media = ByteArray(100) { it.toByte() }
        val ftyp = box("ftyp", "M4A ".toByteArray() + ByteArray(4))
        val moovSize = moov(chunkOffset = 0).size
        val offset = ftyp.size + moovSize + 8
        val clip = file(ftyp + moov(chunkOffset = offset) + box("mdat", media))

        Mp4TagWriter.addTags(clip, artist = "Someone", copyright = "Sample Label")

        assertEquals("Sample Label", CopyrightTagReader.read(clip))
        RandomAccessFile(clip, "r").use { raf ->
            val boxes = Mp4Boxes.topLevel(raf)
            assertEquals(listOf("ftyp", "moov", "mdat"), boxes.map { it.type })
            val mdat = boxes.last()
            // The chunk offset still points at the first media byte.
            assertEquals(mdat.offset + 8, chunkOffset(raf, boxes[1]))
            raf.seek(mdat.offset + 8)
            assertArrayEquals(media, ByteArray(media.size).also { raf.readFully(it) })
        }
    }

    @Test
    fun mp4OffsetsAreKeptWhenMediaComesFirst() {
        val ftyp = box("ftyp", "M4A ".toByteArray() + ByteArray(4))
        val mdat = box("mdat", ByteArray(50) { 7 })
        val clip = file(ftyp + mdat + moov(chunkOffset = ftyp.size + 8))

        Mp4TagWriter.addTags(clip, artist = null, copyright = "Sample Label")

        RandomAccessFile(clip, "r").use { raf ->
            val boxes = Mp4Boxes.topLevel(raf)
            assertEquals((ftyp.size + 8).toLong(), chunkOffset(raf, boxes.last()))
        }
        assertEquals("Sample Label", CopyrightTagReader.read(clip))
    }

    @Test
    fun withoutTagsTheFileIsUnchanged() {
        val bytes = box("ftyp", ByteArray(8)) + moov(chunkOffset = 0) + box("mdat", ByteArray(4))
        val clip = file(bytes)

        Mp4TagWriter.addTags(clip, artist = null, copyright = null)

        assertArrayEquals(bytes, clip.readBytes())
    }

    private fun chunkOffset(raf: RandomAccessFile, moov: Box): Long {
        var box = moov
        listOf("trak", "mdia", "minf", "stbl", "stco").forEach { type ->
            box = Mp4Boxes.children(raf, box.offset + 8, box.offset + box.size).first { it.type == type }
        }
        raf.seek(box.offset + 8 + 4 + 4)
        return raf.readInt().toLong()
    }

    private fun moov(chunkOffset: Int): ByteArray {
        val stco = box("stco", ByteBuffer.allocate(12).putInt(0).putInt(1).putInt(chunkOffset).array())
        return box("moov", box("mvhd", ByteArray(20)) + box("trak", box("mdia", box("minf", box("stbl", stco)))))
    }

    private fun box(type: String, content: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + content.size).putInt(8 + content.size).put(type.toByteArray(Charsets.ISO_8859_1))
            .put(content).array()

    private fun id3Frame(id: String, content: ByteArray): ByteArray =
        id.toByteArray() + ByteBuffer.allocate(4).putInt(content.size).array() + byteArrayOf(0, 0) + content

    private fun syncsafe(size: Int): ByteArray = byteArrayOf(
        (size shr 21 and 0x7F).toByte(),
        (size shr 14 and 0x7F).toByte(),
        (size shr 7 and 0x7F).toByte(),
        (
            size and
                0x7F
            ).toByte()
    )

    private fun vorbisComments(vararg entries: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun int(value: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
        val vendor = "generated".toByteArray()
        int(vendor.size)
        out.write(vendor)
        int(entries.size)
        entries.forEach {
            val bytes = it.toByteArray(Charsets.UTF_8)
            int(bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    /** One Ogg page holding [packet]; without [terminated], the packet continues on the next page. */
    private fun oggPage(packet: ByteArray, terminated: Boolean = true): ByteArray {
        val lacing = mutableListOf<Byte>()
        var left = packet.size
        while (left >= 255) {
            lacing += 255.toByte()
            left -= 255
        }
        if (terminated) lacing += left.toByte()
        val header = "OggS".toByteArray() + ByteArray(22) + byteArrayOf(lacing.size.toByte())
        return header + lacing.toByteArray() + packet
    }
}
