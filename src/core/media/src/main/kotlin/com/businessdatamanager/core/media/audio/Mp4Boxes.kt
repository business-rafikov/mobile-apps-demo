package com.businessdatamanager.core.media.audio

import java.io.RandomAccessFile

/** One box of an MPEG-4 file: its type, where it starts and its full size (header included). */
internal data class Box(val type: String, val offset: Long, val size: Long, val headerSize: Int)

/**
 * Reading MPEG-4 (`.m4a`) boxes (`claude/features/capture.md`, *Audio*): the box tree and the `cprt` tag of a source
 * file. Written in-house from the ISO base media file format. [Mp4TagWriter] adds tags.
 */
internal object Mp4Boxes {
    /** Top-level boxes of the file. */
    fun topLevel(raf: RandomAccessFile): List<Box> = children(raf, 0, raf.length())

    /** The boxes inside [start] until [end]. */
    fun children(raf: RandomAccessFile, start: Long, end: Long): List<Box> {
        val boxes = mutableListOf<Box>()
        var pos = start
        while (pos + HEADER <= end) {
            raf.seek(pos)
            val size32 = raf.readInt().toLong() and UINT_MASK
            val type = ByteArray(TYPE_LENGTH).also { raf.readFully(it) }.toString(Charsets.ISO_8859_1)
            val (size, header) = when (size32) {
                0L -> (end - pos) to HEADER
                1L -> raf.readLong() to LARGE_HEADER
                else -> size32 to HEADER
            }
            if (size < header || pos + size > end) break
            boxes += Box(type, pos, size, header)
            pos += size
        }
        return boxes
    }

    /** The copyright of an MPEG-4 source: `moov/udta/meta/ilst/cprt/data`, else the 3GPP `moov/udta/cprt`. */
    fun copyright(raf: RandomAccessFile): String? {
        val udta = topLevel(raf).firstOrNull { it.type == "moov" }
            ?.let { moov -> children(raf, moov.body(), moov.end()).firstOrNull { it.type == "udta" } }
        val udtaChildren = udta?.let { children(raf, it.body(), it.end()) }.orEmpty()
        val data = udtaChildren.firstOrNull { it.type == "meta" }
            ?.let { meta -> children(raf, meta.body() + FULL_BOX, meta.end()).firstOrNull { it.type == "ilst" } }
            ?.let { list -> children(raf, list.body(), list.end()).firstOrNull { it.type == "cprt" } }
            ?.let { item -> children(raf, item.body(), item.end()).firstOrNull { it.type == "data" } }
        // 3GPP: a full box, then a padded 15-bit language code, then a NUL-terminated string.
        return data?.let { readString(raf, it.body() + DATA_PREFIX, it.end()) }
            ?: udtaChildren.firstOrNull { it.type == "cprt" }
                ?.let { readString(raf, it.body() + FULL_BOX + LANGUAGE, it.end())?.trimEnd('\u0000') }
    }

    fun readString(raf: RandomAccessFile, start: Long, end: Long): String? {
        if (end <= start || end - start > MAX_IN_MEMORY) return null
        raf.seek(start)
        return ByteArray((end - start).toInt()).also { raf.readFully(it) }.toString(Charsets.UTF_8)
    }
}

internal fun Box.body() = offset + headerSize

internal fun Box.end() = offset + size

/** Sizes of the ISO base media file format used by the reader and the writer. */
internal const val HEADER = 8
internal const val LARGE_HEADER = 16
internal const val SIZE_LENGTH = 4
internal const val TYPE_LENGTH = 4
internal const val FULL_BOX = 4
internal const val LANGUAGE = 2
internal const val DATA_PREFIX = 8
internal const val UINT_MASK = 0xFFFFFFFFL
internal const val MAX_IN_MEMORY = 16L * 1024 * 1024
