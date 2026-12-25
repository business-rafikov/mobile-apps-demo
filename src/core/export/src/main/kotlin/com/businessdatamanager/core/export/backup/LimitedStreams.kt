package com.businessdatamanager.core.export.backup

import java.io.FilterInputStream
import java.io.InputStream
import net.lingala.zip4j.exception.ZipException

/**
 * The content of one file of a backup, which must not be larger than the backup says: the free space was checked with
 * that [size].
 */
internal class LimitedSize(source: InputStream, private val size: Long) : FilterInputStream(source) {
    private var count = 0L

    override fun read(): Int = super.read().also { if (it >= 0) add(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) add(it) }

    override fun markSupported() = false

    private fun add(bytes: Int) {
        count += bytes
        if (count > size) throw ZipException("Larger than its entry says")
    }
}

/**
 * JSON whose single texts and numbers are at most [MAX_BYTES] long, because the reader keeps each of them in memory as
 * a whole, and whose objects and arrays are nested at most [MAX_DEPTH] deep, because it also remembers every open one.
 */
internal class LimitedJson(source: InputStream) : FilterInputStream(source) {
    private var length = 0
    private var depth = 0
    private var isInText = false
    private var isEscaped = false

    override fun read(): Int = super.read().also { if (it >= 0) check(it.toByte()) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { read ->
        for (index in off until off + read) check(b[index])
    }

    override fun markSupported() = false

    /** Every byte of a UTF-8 sequence differs from the ASCII characters looked for here. */
    private fun check(byte: Byte) {
        val char = byte.toInt().toChar()
        val wasEscaped = isEscaped
        isEscaped = isInText && !wasEscaped && char == '\\'
        val isQuote = char == '"' && !wasEscaped
        if (isQuote) isInText = !isInText
        length = if (isQuote || (!isInText && char in STRUCTURE)) 0 else length + 1
        require(length <= MAX_BYTES) { "Too long value in backup" }
        if (isInText) return
        if (char in OPENING) {
            depth++
        } else if (char in CLOSING) {
            depth--
        }
        require(depth <= MAX_DEPTH) { "Too deeply nested backup" }
    }

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        const val MAX_DEPTH = 16
        const val OPENING = "{["
        const val CLOSING = "}]"
        const val STRUCTURE = "{}[],:"
    }
}

/**
 * The sum of the [sizes] a backup says its files have.
 *
 * @throws IllegalArgumentException when they cannot be true: too large a sum would turn negative and pass the check of
 * the free space
 */
internal fun totalSize(sizes: List<Long>): Long = sizes.fold(0L) { sum, size ->
    require(size in 0..MAX_TOTAL_BYTES - sum) { "Impossible size in backup" }
    sum + size
}

/** Far more than any device stores, and small enough to be added to other sizes. */
private const val MAX_TOTAL_BYTES = Long.MAX_VALUE / 2
