package com.businessdatamanager.core.data

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The smallest files with the structure of a photo or clip, optionally with metadata that must not be restored. */
internal object MediaSamples {
    const val SECRET = "52.5200,13.4050"

    fun jpeg(value: Int, metadata: Boolean = false): ByteArray {
        val exif = segment(0xE1, "Exif\u0000\u0000$SECRET".toByteArray()) + segment(0xFE, SECRET.toByteArray())
        val scan = segment(0xDA, byteArrayOf(1, 1, 0)) + bytes(value, 0xFF, 0x00, 5, 0xFF, 0xD0, 6)
        return bytes(0xFF, 0xD8) + segment(0xE0, "JFIF".toByteArray()) + (if (metadata) exif else ByteArray(0)) +
            segment(0xE2, "ICC_PROFILE\u0000".toByteArray()) + scan + bytes(0xFF, 0xD9) +
            (if (metadata) SECRET.toByteArray() else ByteArray(0))
    }

    fun webp(value: Int, metadata: Boolean = false): ByteArray {
        val flags = byteArrayOf(if (metadata) 0x2C else 0x20) + ByteArray(9)
        val content = "WEBP".toByteArray() + chunk("VP8X", flags) + chunk("ICCP", byteArrayOf(1, 2)) +
            chunk("VP8 ", byteArrayOf(value.toByte())) +
            (if (metadata) chunk("EXIF", SECRET.toByteArray()) + chunk("XMP ", SECRET.toByteArray()) else ByteArray(0))
        return chunk("RIFF", content)
    }

    fun mp4(value: Int, tags: ByteArray = ByteArray(0), madeAt: Byte = 0): ByteArray =
        box("ftyp", "M4A ".toByteArray()) + box("mdat", byteArrayOf(value.toByte())) +
            box("moov", box("mvhd", times(madeAt)) + box("trak", box("tkhd", times(madeAt))) + tags)

    /** The version and flags, two times, and a duration. */
    private fun times(madeAt: Byte) = ByteArray(4) + ByteArray(8) { madeAt } + byteArrayOf(0, 0, 0, 9)

    fun box(type: String, content: ByteArray): ByteArray =
        ByteBuffer.allocate(4).putInt(content.size + 8).array() + type.toByteArray(Charsets.ISO_8859_1) + content

    private fun segment(marker: Int, content: ByteArray) =
        bytes(0xFF, marker, (content.size + 2) shr 8, content.size + 2) + content

    private fun chunk(name: String, content: ByteArray) = name.toByteArray() +
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(content.size).array() + content +
        ByteArray(content.size % 2)

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
