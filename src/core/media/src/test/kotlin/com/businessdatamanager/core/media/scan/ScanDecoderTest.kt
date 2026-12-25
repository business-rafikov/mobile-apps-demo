package com.businessdatamanager.core.media.scan

import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.ScanFormat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanDecoderTest {
    private val decoder = ScanDecoder()

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    private data class Image(val pixels: IntArray, val width: Int, val height: Int)

    /** A white image with the given codes placed side by side, each in a cell of [cellWidth] × [cellHeight]. */
    private fun image(
        format: BarcodeFormat,
        vararg contents: String,
        cellWidth: Int = 300,
        cellHeight: Int = 300,
        charset: String = "UTF-8"
    ): Image {
        val width = cellWidth * contents.size
        val pixels = IntArray(width * cellHeight) { white }
        contents.forEachIndexed { index, content ->
            val matrix: BitMatrix = MultiFormatWriter().encode(
                content,
                format,
                cellWidth,
                cellHeight,
                mapOf(EncodeHintType.CHARACTER_SET to charset, EncodeHintType.MARGIN to 10)
            )
            for (y in 0 until minOf(cellHeight, matrix.height)) {
                for (x in 0 until minOf(cellWidth, matrix.width)) {
                    if (matrix[x, y]) pixels[y * width + index * cellWidth + x] = black
                }
            }
        }
        return Image(pixels, width, cellHeight)
    }

    private fun qr(vararg texts: String) = image(BarcodeFormat.QR_CODE, *texts)

    private fun linear(format: BarcodeFormat, vararg contents: String) =
        image(format, *contents, cellWidth = 600, cellHeight = 200)

    private fun decodeQr(image: Image) = decoder.decodeQr(image.pixels, image.width, image.height)

    private fun decodeBarcode(image: Image, formats: Set<ScanFormat> = ScanFormat.LINEAR) =
        decoder.decodeBarcode(image.pixels, image.width, image.height, formats)

    private fun found(format: ScanFormat, text: String) = ScanDecodeResult.Found(FieldValue.Scan(format, text))

    @Test
    fun decodesQrTextExactly() {
        val raw = "WIFI:S:Office;T:WPA;P:secret;;"
        assertEquals(found(ScanFormat.QR, raw), decodeQr(qr(raw)))
    }

    @Test
    fun keepsNonAsciiAndWhitespaceWithoutBytes() {
        // UTF-8 byte mode: the bytes are exactly the UTF-8 text, so they are not stored.
        val raw = "  Grüße, 東京 – مرحبا\nline 2 "
        assertEquals(found(ScanFormat.QR, raw), decodeQr(qr(raw)))
    }

    @Test
    fun keepsQrBytesThatAreNotUtf8() {
        val image = image(BarcodeFormat.QR_CODE, "café", charset = "ISO-8859-1")
        val value = (decodeQr(image) as ScanDecodeResult.Found).value
        assertArrayEquals(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte()), value.bytes)
    }

    @Test
    fun readsInvertedCodes() {
        val (pixels, width, height) = qr("inverted")
        val inverted = IntArray(pixels.size) { if (pixels[it] == white) black else white }
        assertEquals(found(ScanFormat.QR, "inverted"), decoder.decodeQr(inverted, width, height))
    }

    @Test
    fun emptyImageHasNoCode() {
        val empty = Image(IntArray(200 * 200) { white }, 200, 200)
        assertEquals(ScanDecodeResult.NotFound, decodeQr(empty))
        assertEquals(ScanDecodeResult.NotFound, decodeBarcode(empty))
    }

    @Test
    fun twoDifferentQrsAreRejected() {
        assertEquals(ScanDecodeResult.MultipleFound, decodeQr(qr("first", "second")))
    }

    @Test
    fun twoEqualQrsCountAsOne() {
        assertEquals(found(ScanFormat.QR, "same"), decodeQr(qr("same", "same")))
    }

    @Test
    fun decodesLinearFormats() {
        listOf(
            Triple(BarcodeFormat.EAN_13, ScanFormat.EAN_13, "4006381333931"),
            Triple(BarcodeFormat.EAN_8, ScanFormat.EAN_8, "96385074"),
            Triple(BarcodeFormat.CODE_128, ScanFormat.CODE_128, "ABC-123 x"),
            Triple(BarcodeFormat.CODE_39, ScanFormat.CODE_39, "PART-42"),
            Triple(BarcodeFormat.ITF, ScanFormat.ITF, "12345678")
        ).forEach { (zxing, format, text) ->
            assertEquals(found(format, text), decodeBarcode(linear(zxing, text)))
        }
    }

    @Test
    fun linearValuesHaveNoBytes() {
        val value = (decodeBarcode(linear(BarcodeFormat.CODE_128, "ABC")) as ScanDecodeResult.Found).value
        assertNull(value.bytes)
    }

    @Test
    fun barcodeFormatsAreRestricted() {
        val ean = linear(BarcodeFormat.EAN_13, "4006381333931")
        assertEquals(ScanDecodeResult.NotFound, decodeBarcode(ean, setOf(ScanFormat.CODE_128)))
        assertTrue(decodeBarcode(ean, setOf(ScanFormat.EAN_13)) is ScanDecodeResult.Found)
    }

    @Test
    fun qrIsNotReadAsBarcodeAndBarcodeNotAsQr() {
        assertEquals(ScanDecodeResult.NotFound, decodeBarcode(qr("text")))
        assertEquals(ScanDecodeResult.NotFound, decodeQr(linear(BarcodeFormat.CODE_128, "ABC")))
    }

    @Test
    fun twoDifferentBarcodesAreRejected() {
        assertEquals(
            ScanDecodeResult.MultipleFound,
            decodeBarcode(linear(BarcodeFormat.CODE_128, "FIRST", "SECOND"))
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun pixelCountMustMatchSize() {
        decoder.decodeQr(IntArray(10), 5, 5)
    }

    @Test(expected = IllegalArgumentException::class)
    fun barcodeFormatsMustBeLinear() {
        decodeBarcode(qr("x"), setOf(ScanFormat.QR))
    }

    @Test
    fun everyLinearFormatHasAZxingName() {
        assertEquals(ScanFormat.entries.toSet(), ScanDecoder.ZXING_FORMATS.values.toSet())
    }

    @Test
    fun sampleSizeKeepsEnoughResolution() {
        assertEquals(1, ScanImageReader.sampleSize(4000, 3000))
        assertEquals(2, ScanImageReader.sampleSize(4096, 3072))
        assertEquals(4, ScanImageReader.sampleSize(8192, 6144))
        assertEquals(1, ScanImageReader.sampleSize(1000, 800))
    }
}
