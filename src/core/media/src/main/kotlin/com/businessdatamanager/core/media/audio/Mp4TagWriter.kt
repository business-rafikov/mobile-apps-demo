package com.businessdatamanager.core.media.audio

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Adds the `©ART` and `cprt` tags to a clip written by `MediaMuxer`, which cannot write them
 * (`claude/features/capture.md`, *Audio*). This is container writing, never decoding. Written in-house from the ISO
 * base media file format.
 */
internal object Mp4TagWriter {
    /**
     * Rewrites [file] with an `ilst` holding [artist] (`©ART`) and [copyright] (`cprt`) in `moov/udta/meta`, replacing
     * any `meta` there. Chunk offsets are shifted when `moov` comes before the media data. Nothing happens without a
     * tag to write.
     *
     * @throws IOException when [file] cannot be read as a clip or the result cannot be written
     */
    fun addTags(file: File, artist: String?, copyright: String?) {
        val items = listOfNotNull(artist?.let { ARTIST to it }, copyright?.let { "cprt" to it })
        if (items.isEmpty()) return
        val temp = File(file.parentFile, "${file.name}.tags")
        try {
            RandomAccessFile(file, "r").use { raf -> write(raf, items, temp) }
            if (!temp.renameTo(file)) throw IOException("rename failed")
        } finally {
            temp.delete()
        }
    }

    private fun write(raf: RandomAccessFile, items: List<Pair<String, String>>, temp: File) {
        val boxes = Mp4Boxes.topLevel(raf)
        val moov = boxes.firstOrNull { it.type == "moov" } ?: throw IOException("no moov box")
        val mediaAfterMoov = boxes.any { it.type == "mdat" && it.offset > moov.offset }
        val tagged = taggedMoov(raf, moov, items)
        val delta = tagged.size - moov.size
        val moovBytes = if (mediaAfterMoov && delta != 0L) shiftChunkOffsets(tagged, delta) else tagged
        FileOutputStream(temp).use { out ->
            boxes.forEach { box -> if (box == moov) out.write(moovBytes) else copy(raf, box, out) }
            out.fd.sync()
        }
    }

    private fun taggedMoov(raf: RandomAccessFile, moov: Box, items: List<Pair<String, String>>): ByteArray {
        val children = Mp4Boxes.children(raf, moov.body(), moov.end())
        val udta = children.firstOrNull { it.type == "udta" }
        val udtaContent = ByteArrayOutputStream()
        udta?.let { Mp4Boxes.children(raf, it.body(), it.end()).filter { box -> box.type != "meta" } }
            ?.forEach { udtaContent.write(bytes(raf, it)) }
        udtaContent.write(meta(items))
        val content = ByteArrayOutputStream()
        children.filter { it.type != "udta" }.forEach { content.write(bytes(raf, it)) }
        content.write(box("udta", udtaContent.toByteArray()))
        return box("moov", content.toByteArray())
    }

    /** `meta` (full box) with the iTunes-style `hdlr` and an `ilst` of UTF-8 `data` items. */
    private fun meta(items: List<Pair<String, String>>): ByteArray {
        val hdlr = ByteBuffer.allocate(HDLR_CONTENT).apply {
            putInt(0) // version and flags
            putInt(0) // pre-defined
            put("mdir".toByteArray(Charsets.ISO_8859_1))
            put("appl".toByteArray(Charsets.ISO_8859_1))
            putLong(0) // reserved
            put(0) // empty name
        }.array()
        val ilst = ByteArrayOutputStream()
        items.forEach { (type, text) ->
            val data = ByteBuffer.allocate(DATA_PREFIX).apply {
                putInt(UTF8_TYPE) // version 0, type 1 = UTF-8
                putInt(0) // locale
            }.array() + text.toByteArray(Charsets.UTF_8)
            ilst.write(box(type, box("data", data)))
        }
        return box("meta", ByteArray(FULL_BOX) + box("hdlr", hdlr) + box("ilst", ilst.toByteArray()))
    }

    /** Adds [delta] to every `stco` and `co64` entry inside [moov]. */
    internal fun shiftChunkOffsets(moov: ByteArray, delta: Long): ByteArray {
        val buffer = ByteBuffer.wrap(moov)
        fun walk(start: Int, end: Int) {
            var pos = start
            while (pos + HEADER <= end) {
                val size = buffer.getInt(pos)
                val type = String(moov, pos + SIZE_LENGTH, TYPE_LENGTH, Charsets.ISO_8859_1)
                if (size < HEADER || pos + size > end) return
                when (type) {
                    in CONTAINERS -> walk(pos + HEADER, pos + size)

                    "stco" -> repeat(buffer.getInt(pos + HEADER + FULL_BOX)) { i ->
                        val at = pos + HEADER + FULL_BOX + SIZE_LENGTH + i * SIZE_LENGTH
                        buffer.putInt(at, ((buffer.getInt(at).toLong() and UINT_MASK) + delta).toInt())
                    }

                    "co64" -> repeat(buffer.getInt(pos + HEADER + FULL_BOX)) { i ->
                        val at = pos + HEADER + FULL_BOX + SIZE_LENGTH + i * Long.SIZE_BYTES
                        buffer.putLong(at, buffer.getLong(at) + delta)
                    }
                }
                pos += size
            }
        }
        walk(HEADER, moov.size)
        return moov
    }

    private fun box(type: String, content: ByteArray): ByteArray = ByteBuffer.allocate(HEADER + content.size).apply {
        putInt(HEADER + content.size)
        put(type.toByteArray(Charsets.ISO_8859_1))
        put(content)
    }.array()

    private fun bytes(raf: RandomAccessFile, box: Box): ByteArray {
        if (box.size > MAX_IN_MEMORY) throw IOException("box too large")
        raf.seek(box.offset)
        return ByteArray(box.size.toInt()).also { raf.readFully(it) }
    }

    private fun copy(raf: RandomAccessFile, box: Box, out: FileOutputStream) {
        raf.seek(box.offset)
        val buffer = ByteArray(COPY_BUFFER)
        var left = box.size
        while (left > 0) {
            val read = raf.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (read <= 0) throw EOFException()
            out.write(buffer, 0, read)
            left -= read
        }
    }

    private const val ARTIST = "\u00A9ART"
    private const val UTF8_TYPE = 1
    private const val HDLR_CONTENT = 25
    private const val COPY_BUFFER = 64 * 1024
    private val CONTAINERS = setOf("trak", "mdia", "minf", "stbl")
}
