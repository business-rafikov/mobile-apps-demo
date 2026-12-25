package com.businessdatamanager.core.media.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Reads the copyright tag of an audio file, which the platform has no key for (`claude/features/capture.md`,
 * *Audio*): ID3v2 `TCOP`, MPEG-4 `cprt` and Vorbis/Opus/FLAC `COPYRIGHT` comments. Written in-house from the format
 * specifications. Never throws for damaged input: whatever cannot be read counts as no tag. The tag text is user
 * content and is never logged.
 */
internal object CopyrightTagReader {
    fun read(file: File): String? = try {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(HEAD_BYTES)
            raf.readFully(head, 0, minOf(HEAD_BYTES.toLong(), raf.length()).toInt())
            when {
                head.startsWith("ID3") -> Id3.copyright(raf)
                head.startsWith("OggS") -> Ogg.copyright(raf)
                head.startsWith("fLaC") -> Flac.copyright(raf)
                head.latin1(MP4_TYPE_OFFSET, MAGIC_LENGTH) == "ftyp" -> Mp4Boxes.copyright(raf)
                else -> null
            }
        }?.trim()?.takeIf { it.isNotEmpty() }
    } catch (_: IOException) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: BufferUnderflowException) {
        null
    } catch (_: NegativeArraySizeException) {
        null
    }

    private fun ByteArray.startsWith(magic: String) = size >= magic.length &&
        magic.indices.all { this[it] == magic[it].code.toByte() }

    private const val HEAD_BYTES = 12
    private const val MP4_TYPE_OFFSET = 4

    /** Tags larger than this are not read (a cover picture may make a comment block several MB large). */
    internal const val MAX_TAG_BYTES = 16 * 1024 * 1024
}

/** ID3v2.2–2.4 (the tag at the start of MP3 files). */
private object Id3 {
    fun copyright(raf: RandomAccessFile): String? {
        val header = ByteArray(HEADER).also {
            raf.seek(0)
            raf.readFully(it)
        }
        val version = header[VERSION_AT].toInt()
        val size = syncsafe(header, SIZE_AT)
        val readable = version in MIN_VERSION..MAX_VERSION && size <= CopyrightTagReader.MAX_TAG_BYTES
        return if (readable) frameText(tag(raf, size, version, header[FLAGS_AT].toInt()), version) else null
    }

    /** The tag body, with whole-tag unsynchronisation (2.2 and 2.3) undone and the extended header skipped. */
    private fun tag(raf: RandomAccessFile, size: Int, version: Int, flags: Int): Tag {
        val raw = ByteArray(size).also { raf.readFully(it) }
        val body = if (version < MAX_VERSION && flags and UNSYNC != 0) removeUnsync(raw) else raw
        val start = if (version >= V3 && flags and EXTENDED != 0) extendedHeaderSize(body, version) else 0
        return Tag(body, start)
    }

    private fun frameText(tag: Tag, version: Int): String? {
        val layout = FrameLayout.of(version)
        var pos = tag.start
        var found: ByteArray? = null
        while (found == null && pos + layout.header <= tag.data.size && tag.data[pos] != 0.toByte()) {
            val id = tag.data.latin1(pos, layout.idLength)
            val frameSize = layout.size(tag.data, pos)
            val start = pos + layout.header
            if (frameSize <= 0 || start + frameSize > tag.data.size) break
            if (id == layout.copyrightId) found = tag.data.copyOfRange(start, start + frameSize)
            pos = start + frameSize
        }
        return found?.let(::text)
    }

    /** A text frame: an encoding byte, then the text; several values are separated by NUL, the first is used. */
    private fun text(frame: ByteArray): String? = frame.firstOrNull()?.let { encoding(it.toInt()) }
        ?.let { charset -> String(frame, 1, frame.size - 1, charset).split('\u0000').firstOrNull() }

    /** The text encodings of ID3v2, by their code (0–3). */
    private fun encoding(code: Int): Charset? =
        listOf(Charsets.ISO_8859_1, Charsets.UTF_16, Charsets.UTF_16BE, Charsets.UTF_8).getOrNull(code)

    private fun extendedHeaderSize(tag: ByteArray, version: Int): Int =
        if (version == V3) ByteBuffer.wrap(tag, 0, Int.SIZE_BYTES).int + Int.SIZE_BYTES else syncsafe(tag, 0)

    private fun removeUnsync(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size)
        var i = 0
        while (i < data.size) {
            out.write(data[i].toInt())
            i += if (data[i] == UNSYNC_MARK && i + 1 < data.size && data[i + 1] == 0.toByte()) 2 else 1
        }
        return out.toByteArray()
    }

    fun syncsafe(data: ByteArray, at: Int): Int = (0 until Int.SIZE_BYTES).fold(0) { value, i ->
        (value shl SYNCSAFE_BITS) or (data.u8(at + i) and SYNCSAFE_MASK)
    }

    private class Tag(val data: ByteArray, val start: Int)

    /** Frame header layout per version: 2.2 uses 3-character IDs and 3-byte sizes. */
    private enum class FrameLayout(val idLength: Int, val header: Int, val copyrightId: String) {
        V22(idLength = 3, header = 6, copyrightId = "TCR"),
        V23(idLength = 4, header = 10, copyrightId = "TCOP"),
        V24(idLength = 4, header = 10, copyrightId = "TCOP");

        fun size(data: ByteArray, pos: Int): Int = when (this) {
            V22 -> uint24(data, pos + V22_SIZE_AT)
            V23 -> ByteBuffer.wrap(data, pos + V23_SIZE_AT, Int.SIZE_BYTES).int
            V24 -> syncsafe(data, pos + V23_SIZE_AT)
        }

        companion object {
            fun of(version: Int) = when (version) {
                MIN_VERSION -> V22
                V3 -> V23
                else -> V24
            }
        }
    }

    private const val HEADER = 10
    private const val VERSION_AT = 3
    private const val FLAGS_AT = 5
    private const val SIZE_AT = 6
    private const val V22_SIZE_AT = 3
    private const val V23_SIZE_AT = 4
    private const val MIN_VERSION = 2
    private const val V3 = 3
    private const val MAX_VERSION = 4
    private const val UNSYNC = 0x80
    private const val EXTENDED = 0x40
    private const val UNSYNC_MARK = 0xFF.toByte()
    private const val SYNCSAFE_BITS = 7
    private const val SYNCSAFE_MASK = 0x7F
}

/** Ogg Vorbis and Ogg Opus: the comment header is the second packet of the stream. */
private object Ogg {
    fun copyright(raf: RandomAccessFile): String? = secondPacket(raf)?.let(::comments)
        ?.let { VorbisComments.value(it, "COPYRIGHT") }

    private fun comments(packet: ByteArray): ByteArray? = when {
        packet.size > VORBIS_PREFIX && packet[0] == VORBIS_COMMENT_TYPE &&
            packet.latin1(1, VORBIS_NAME.length) == VORBIS_NAME -> packet.copyOfRange(VORBIS_PREFIX, packet.size)

        packet.size > OPUS_PREFIX && packet.latin1(0, OPUS_PREFIX) == "OpusTags" ->
            packet.copyOfRange(OPUS_PREFIX, packet.size)

        else -> null
    }

    /** Joins the lacing segments of the first pages until the second packet is complete. */
    private fun secondPacket(raf: RandomAccessFile): ByteArray? {
        raf.seek(0)
        val reader = PacketReader()
        while (reader.result == null && reader.read < CopyrightTagReader.MAX_TAG_BYTES && reader.page(raf)) Unit
        return reader.result
    }

    private class PacketReader {
        private val current = ByteArrayOutputStream()
        private var packetIndex = 0
        var read = 0L
        var result: ByteArray? = null

        /** Reads one page; `false` at the end of the data or on a damaged page. */
        fun page(raf: RandomAccessFile): Boolean {
            val header = ByteArray(PAGE_HEADER)
            val valid = raf.read(header) == PAGE_HEADER && header.latin1(0, MAGIC_LENGTH) == "OggS"
            if (valid) {
                val segments = ByteArray(header[PAGE_HEADER - 1].toInt() and BYTE_MASK).also { raf.readFully(it) }
                segments.forEach { segment(raf, it.toInt() and BYTE_MASK) }
            }
            return valid
        }

        private fun segment(raf: RandomAccessFile, length: Int) {
            val data = ByteArray(length).also { raf.readFully(it) }
            read += length
            if (packetIndex == 1) current.write(data)
            // A segment shorter than 255 bytes ends its packet.
            if (length < MAX_SEGMENT) {
                if (packetIndex == 1 && result == null) result = current.toByteArray()
                packetIndex++
            }
        }
    }

    private const val PAGE_HEADER = 27
    private const val MAX_SEGMENT = 255
    private const val VORBIS_COMMENT_TYPE: Byte = 3
    private const val VORBIS_NAME = "vorbis"
    private const val VORBIS_PREFIX = 7
    private const val OPUS_PREFIX = 8
}

/** FLAC: metadata blocks after `fLaC`; type 4 holds Vorbis comments. */
private object Flac {
    fun copyright(raf: RandomAccessFile): String? {
        var pos = MAGIC_LENGTH.toLong()
        var comments: ByteArray? = null
        var last = false
        while (comments == null && !last && pos + BLOCK_HEADER <= raf.length()) {
            raf.seek(pos)
            val header = ByteArray(BLOCK_HEADER).also { raf.readFully(it) }
            last = header[0].toInt() and LAST_BLOCK != 0
            val length = uint24(header, 1)
            val isComments = header[0].toInt() and TYPE_MASK == VORBIS_COMMENT
            if (isComments && length <= CopyrightTagReader.MAX_TAG_BYTES) {
                comments = ByteArray(length).also { raf.readFully(it) }
            }
            pos += BLOCK_HEADER + length
        }
        return comments?.let { VorbisComments.value(it, "COPYRIGHT") }
    }

    private const val BLOCK_HEADER = 4
    private const val LAST_BLOCK = 0x80
    private const val TYPE_MASK = 0x7F
    private const val VORBIS_COMMENT = 4
}

/** The Vorbis comment structure (little endian): vendor, then `KEY=value` entries in UTF-8. */
private object VorbisComments {
    fun value(data: ByteArray, key: String): String? {
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val vendorLength = buffer.int
        buffer.position(buffer.position() + vendorLength)
        val count = buffer.int
        // Each entry has at least its length, so a damaged count cannot reserve more memory than the data takes.
        require(count in 0..buffer.remaining() / Int.SIZE_BYTES) { "damaged comments" }
        val entries = List(count) {
            val length = buffer.int
            String(data, buffer.position(), length, Charsets.UTF_8).also { buffer.position(buffer.position() + length) }
        }
        return entries.firstNotNullOfOrNull { entry ->
            val separator = entry.indexOf('=')
            entry.substring(separator + 1).takeIf { separator > 0 && entry.substring(0, separator).equals(key, true) }
        }
    }
}

private const val MAGIC_LENGTH = 4
private const val BYTE_MASK = 0xFF

internal fun ByteArray.u8(at: Int): Int = this[at].toInt() and BYTE_MASK

/** A big-endian 24-bit size. */
private fun uint24(data: ByteArray, at: Int): Int =
    (data.u8(at) shl (2 * Byte.SIZE_BITS)) or (data.u8(at + 1) shl Byte.SIZE_BITS) or data.u8(at + 2)

internal fun ByteArray.latin1(at: Int, length: Int): String = String(this, at, length, Charsets.ISO_8859_1)
