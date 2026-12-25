package com.businessdatamanager.core.data.backup

import com.businessdatamanager.core.data.AudioService
import com.businessdatamanager.core.data.PhotoMimeType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Photos and clips of a backup (`claude/data/data-lifecycle.md`, *Backup & restore*). The app's own ones carry no
 * metadata, but a backup can come from anywhere: a file of another kind is refused, and location, device and other
 * metadata are removed without touching the picture or the sound. Written in-house from the format specifications.
 */
internal object RestoredMedia {
    /** Far above any photo or clip header the app writes, so a crafted one cannot fill the memory. */
    const val MAX_IN_MEMORY = 32 * 1024 * 1024

    /**
     * The content of [source] to store as [fileName]; closing it closes [source].
     *
     * @throws IllegalArgumentException when it is not a file of the kind its name says; for a clip also while reading
     */
    fun checked(fileName: String, source: InputStream): InputStream =
        when (val extension = fileName.substringAfterLast('.')) {
            AudioService.EXTENSION -> CleanMp4(DataInputStream(source))
            PhotoMimeType.JPEG.extension -> cleaned(source, ::cleanJpeg)
            PhotoMimeType.WEBP.extension -> cleaned(source, ::cleanWebp)
            else -> throw IllegalArgumentException("Unknown file type $extension")
        }

    private fun cleaned(source: InputStream, clean: (ByteArray) -> ByteArray): InputStream {
        val content = source.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            generateSequence { input.read(buffer).takeIf { it >= 0 } }.forEach {
                out.write(buffer, 0, it)
                require(out.size() <= MAX_IN_MEMORY) { "Too large photo in backup" }
            }
            out.toByteArray()
        }
        return clean(content).inputStream()
    }

    /** Keeps the picture and its colour profile; everything after the end of the picture is dropped too. */
    internal fun cleanJpeg(content: ByteArray): ByteArray {
        require(content.marker(0) == JPEG_START) { "Not a JPEG" }
        val out = ByteArrayOutputStream(content.size)
        out.write(content, 0, MARKER_BYTES)
        var position = MARKER_BYTES
        while (content.marker(position) != JPEG_END) {
            val marker = content.marker(position)
            require(marker in JPEG_SEGMENTS) { "Damaged JPEG" }
            val header = position + MARKER_BYTES
            val length = (content.unsigned(header) shl Byte.SIZE_BITS) or content.unsigned(header + 1)
            require(length >= LENGTH_BYTES) { "Damaged JPEG" }
            var end = header + length
            if (marker == JPEG_SCAN) end = endOfScan(content, end)
            require(end <= content.size) { "Truncated JPEG" }
            if (isPicture(content, marker, header + LENGTH_BYTES)) out.write(content, position, end - position)
            position = end
        }
        out.write(content, position, MARKER_BYTES)
        return out.toByteArray()
    }

    private fun isPicture(content: ByteArray, marker: Int, data: Int): Boolean = when (marker) {
        JPEG_JFIF, JPEG_ADOBE -> true
        JPEG_PROFILE -> content.startsWith(PROFILE_NAME, data)
        in JPEG_APPLICATION, JPEG_COMMENT -> false
        else -> true
    }

    /** The next marker that is neither an escaped byte of the picture nor a restart marker. */
    private fun endOfScan(content: ByteArray, start: Int): Int {
        var position = start
        while (content.unsigned(position) != MARKER ||
            content.unsigned(position + 1).let { it == 0 || it in RESTARTS }
        ) {
            position++
        }
        return position
    }

    /** The marker at [at], without fill bytes; -1 when there is none. */
    private fun ByteArray.marker(at: Int): Int = if (unsigned(at) == MARKER) unsigned(at + 1) else -1

    /** Drops the EXIF and XMP chunks and their flags. */
    internal fun cleanWebp(content: ByteArray): ByteArray {
        require(content.startsWith("RIFF", 0) && content.startsWith("WEBP", WEBP_AT)) { "Not a WebP" }
        val fileEnd = content.littleEndian().getInt(CHUNK_NAME).toLong() + CHUNK_HEADER
        require(fileEnd in WEBP_HEADER..content.size) { "Truncated WebP" }
        val out = ByteArrayOutputStream(content.size)
        out.write(content, 0, WEBP_HEADER)
        var position = WEBP_HEADER
        while (position < fileEnd) {
            require(fileEnd - position >= CHUNK_HEADER) { "Damaged WebP" }
            val size = content.littleEndian().getInt(position + CHUNK_NAME)
            require(size in 0..content.size - position - CHUNK_HEADER) { "Damaged WebP" }
            // Chunks are padded to an even length.
            val end = minOf(position + CHUNK_HEADER + size + size % 2, content.size)
            if (WEBP_KEPT.any { content.startsWith(it, position) }) {
                val chunk = content.copyOfRange(position, end)
                if (chunk.startsWith("VP8X", 0)) {
                    require(size > 0) { "Damaged WebP" }
                    chunk[CHUNK_HEADER] = (chunk[CHUNK_HEADER].toInt() and WEBP_METADATA.inv()).toByte()
                }
                out.write(chunk)
            }
            position = end
        }
        return out.toByteArray().also { it.littleEndian().putInt(CHUNK_NAME, it.size - CHUNK_HEADER) }
    }

    private fun ByteArray.littleEndian() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)

    private fun ByteArray.unsigned(at: Int): Int {
        require(at in indices) { "Truncated photo in backup" }
        return this[at].toInt() and BYTE
    }

    internal fun ByteArray.startsWith(text: String, at: Int): Boolean =
        at + text.length <= size && text.indices.all { this[at + it].toInt() == text[it].code }

    private const val BYTE = 0xFF
    private const val MARKER = 0xFF
    private const val MARKER_BYTES = 2
    private const val LENGTH_BYTES = 2
    private const val JPEG_START = 0xD8
    private const val JPEG_END = 0xD9
    private const val JPEG_SCAN = 0xDA
    private const val JPEG_JFIF = 0xE0
    private const val JPEG_PROFILE = 0xE2
    private const val JPEG_ADOBE = 0xEE
    private const val JPEG_COMMENT = 0xFE
    private const val PROFILE_NAME = "ICC_PROFILE"
    private val JPEG_SEGMENTS = 0xC0..0xFE
    private val JPEG_APPLICATION = 0xE0..0xEF
    private val RESTARTS = 0xD0..0xD7

    private const val WEBP_AT = 8
    private const val WEBP_HEADER = 12
    private const val CHUNK_NAME = 4
    private const val CHUNK_HEADER = 8

    /** The flags "has EXIF" and "has XMP" of the `VP8X` chunk. */
    private const val WEBP_METADATA = 0x0C
    private val WEBP_KEPT = listOf("VP8 ", "VP8L", "VP8X", "ALPH", "ICCP")
}

/**
 * An MPEG-4 clip whose metadata is overwritten with an empty `free` box of the same size, so that the positions stored
 * in the file stay right. Kept are the artist and the copyright (`claude/features/capture.md`, *Audio*). Only the
 * sound itself is passed on unread.
 */
private class CleanMp4(private val source: DataInputStream) : InputStream() {
    private var isFirst = true
    private var hasMovie = false

    /** What is passed on next: bytes in memory, then [passing] bytes of the source. */
    private var ready = ByteArrayInputStream(ByteArray(0))
    private var passing = 0L

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) < 0) -1 else one[0].toUByte().toInt()
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        var hasMore = true
        while (len > 0 && hasMore && isBoxDone()) hasMore = nextBox()
        return when {
            !hasMore -> -1
            ready.available() > 0 || len == 0 -> ready.read(b, off, len).coerceAtLeast(0)
            else -> pass(b, off, minOf(len.toLong(), passing).toInt())
        }
    }

    private fun isBoxDone() = ready.available() == 0 && passing == 0L

    private fun pass(b: ByteArray, off: Int, len: Int): Int {
        val read = source.read(b, off, len)
        require(read > 0) { "Truncated clip in backup" }
        passing -= read
        return read
    }

    override fun close() = source.close()

    /** @return `false` at the end of the file */
    private fun nextBox(): Boolean {
        val first = source.read()
        if (first < 0) {
            require(hasMovie) { "Incomplete clip in backup" }
            return false
        }
        try {
            val start = ByteArray(BOX_HEADER).also {
                it[0] = first.toByte()
                source.readFully(it, 1, BOX_HEADER - 1)
            }
            val type = start.typeAt(0)
            require(!isFirst || type == "ftyp") { "Not an MPEG-4 clip" }
            isFirst = false
            if (type == "moov") hasMovie = true
            open(type, start)
        } catch (e: EOFException) {
            throw IllegalArgumentException("Truncated clip in backup", e)
        }
        return true
    }

    private fun open(type: String, start: ByteArray) {
        val short = ByteBuffer.wrap(start).int.toLong() and 0xFFFFFFFFL
        if (type == "mdat") {
            val header = if (short == LARGE) start + ByteArray(Long.SIZE_BYTES).also(source::readFully) else start
            val size = when (short) {
                LARGE -> ByteBuffer.wrap(header).getLong(BOX_HEADER)
                TO_THE_END -> Long.MAX_VALUE
                else -> short
            }
            require(short != TO_THE_END && size >= header.size) { "Damaged clip in backup" }
            ready = header.inputStream()
            passing = size - header.size
        } else {
            require(short in BOX_HEADER..RestoredMedia.MAX_IN_MEMORY) { "Damaged clip in backup" }
            val box = start.copyOf(short.toInt())
            source.readFully(box, BOX_HEADER, box.size - BOX_HEADER)
            clean(box, 0, box.size, TOP_LEVEL)
            ready = box.inputStream()
        }
    }

    /** Empties each box from [start] to [end] that [kept] does not name; looks into those with rules of their own. */
    private fun clean(data: ByteArray, start: Int, end: Int, kept: Map<String, Rule>) {
        var position = start
        while (position < end) {
            require(end - position >= BOX_HEADER) { "Damaged clip in backup" }
            val size = ByteBuffer.wrap(data).getInt(position)
            require(size in BOX_HEADER..end - position) { "Damaged clip in backup" }
            val rule = kept[data.typeAt(position)]
            if (rule == null) {
                "free".forEachIndexed { index, char -> data[position + TYPE_AT + index] = char.code.toByte() }
                data.fill(0, position + BOX_HEADER, position + size)
            } else if (rule.hasTimes) {
                // Version and flags, then the times of creation and change: 32 bits each, 64 in version 1.
                val times = position + BOX_HEADER + FLAGS
                require(size >= BOX_HEADER + FLAGS) { "Damaged clip in backup" }
                val length = 2 * if (data[position + BOX_HEADER].toInt() == 0) Int.SIZE_BYTES else Long.SIZE_BYTES
                data.fill(0, times, minOf(times + length, position + size))
            } else if (rule.inside.isNotEmpty()) {
                clean(data, position + BOX_HEADER + rule.prefix, position + size, rule.inside)
            }
            position += size
        }
    }

    private fun ByteArray.typeAt(position: Int) = String(this, position + TYPE_AT, TYPE_AT, Charsets.ISO_8859_1)

    /**
     * @property prefix bytes before the first inner box
     * @property inside empty = the content stays as it is
     * @property hasTimes the box says when the file was made
     */
    private class Rule(val prefix: Int = 0, val inside: Map<String, Rule> = emptyMap(), val hasTimes: Boolean = false)

    private companion object {
        const val BOX_HEADER = 8
        const val TYPE_AT = 4
        const val TO_THE_END = 0L
        const val LARGE = 1L
        const val FLAGS = 4
        val AS_IT_IS = Rule()
        val WITHOUT_TIMES = Rule(hasTimes = true)

        val TAGS = mapOf("\u00A9ART" to AS_IT_IS, "cprt" to AS_IT_IS)
        val META = Rule(prefix = FLAGS, inside = mapOf("hdlr" to AS_IT_IS, "ilst" to Rule(inside = TAGS)))
        val MEDIA = Rule(inside = mapOf("mdhd" to WITHOUT_TIMES, "hdlr" to AS_IT_IS, "minf" to AS_IT_IS))
        val TRACK = Rule(inside = mapOf("tkhd" to WITHOUT_TIMES, "edts" to AS_IT_IS, "mdia" to MEDIA))
        val MOVIE = Rule(
            inside = mapOf("mvhd" to WITHOUT_TIMES, "trak" to TRACK, "udta" to Rule(inside = mapOf("meta" to META)))
        )
        val TOP_LEVEL = mapOf("ftyp" to AS_IT_IS, "moov" to MOVIE)
    }
}
