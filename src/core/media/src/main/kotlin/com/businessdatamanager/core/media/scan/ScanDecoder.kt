package com.businessdatamanager.core.media.scan

import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.ScanFormat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader

/**
 * Result of decoding one image (`claude/features/capture.md`, *Scanned codes*). Never contains or logs the image
 * itself.
 */
sealed interface ScanDecodeResult {
    /** Exactly one code was found; its text is exactly as decoded. */
    data class Found(val value: FieldValue.Scan) : ScanDecodeResult

    /** No code of the wanted kind in the image. */
    data object NotFound : ScanDecodeResult

    /** Several different codes: the user must take a picture of one only. */
    data object MultipleFound : ScanDecodeResult

    /** A code was detected but could not be read (damaged, blurred, too small). */
    data object Unreadable : ScanDecodeResult
}

/**
 * Decodes QRs and linear barcodes from ARGB pixels with ZXing, fully on the device (claude/main/field-types.md,
 * *Scanned codes*). Pure JVM:
 * the Android part ([ScanImageReader]) only turns an image into pixels.
 */
class ScanDecoder {
    /** Reads one QR, for a `QR` field. */
    fun decodeQr(pixels: IntArray, width: Int, height: Int): ScanDecodeResult =
        decode(pixels, width, height) { findQrs(it) }

    /** Reads one linear barcode of [formats], for a `BARCODE` field. */
    fun decodeBarcode(
        pixels: IntArray,
        width: Int,
        height: Int,
        formats: Set<ScanFormat> = ScanFormat.LINEAR
    ): ScanDecodeResult {
        require(formats.isNotEmpty() && formats.all { it.isLinear }) { "only linear formats" }
        val hints = hints(ZXING_FORMATS.filterValues { it in formats }.keys)
        return decode(pixels, width, height) { findBarcodes(it, hints) }
    }

    private fun decode(
        pixels: IntArray,
        width: Int,
        height: Int,
        find: (BinaryBitmap) -> List<FieldValue.Scan>?
    ): ScanDecodeResult {
        require(pixels.size == width * height) { "pixels do not match the size" }
        val source = RGBLuminanceSource(width, height, pixels)
        // Light codes on a dark background: retry on the inverted image when nothing was found.
        val normal = find(source.bitmap())
        val values = if (normal?.isEmpty() == true) find(source.invert().bitmap()) else normal
        return when {
            values == null -> ScanDecodeResult.Unreadable
            values.isEmpty() -> ScanDecodeResult.NotFound
            values.size > 1 -> ScanDecodeResult.MultipleFound
            else -> ScanDecodeResult.Found(values.single())
        }
    }

    /** The distinct QRs found; `null` = a QR was detected but unreadable. */
    private fun findQrs(bitmap: BinaryBitmap): List<FieldValue.Scan>? = try {
        QRCodeMultiReader().decodeMultiple(bitmap, QR_HINTS).mapNotNull(::toScan).distinct()
    } catch (_: NotFoundException) {
        // The multi reader misses some single codes the plain reader finds.
        single { listOfNotNull(toScan(QRCodeReader().decode(bitmap, QR_HINTS))) }
    }

    /** The distinct barcodes found; `null` = a barcode was detected but unreadable. */
    private fun findBarcodes(bitmap: BinaryBitmap, hints: Map<DecodeHintType, Any>): List<FieldValue.Scan>? {
        val reader = MultiFormatReader().apply { setHints(hints) }
        return try {
            GenericMultipleBarcodeReader(reader).decodeMultiple(bitmap, hints).mapNotNull(::toScan).distinct()
        } catch (_: NotFoundException) {
            single { listOfNotNull(toScan(reader.decodeWithState(bitmap))) }
        }
    }

    /** `null` = detected but unreadable (checksum or format error); empty = nothing found. */
    private fun single(read: () -> List<FieldValue.Scan>): List<FieldValue.Scan>? = try {
        read()
    } catch (_: NotFoundException) {
        emptyList()
    } catch (_: ReaderException) {
        null
    }

    private fun LuminanceSource.bitmap() = BinaryBitmap(HybridBinarizer(this))

    internal companion object {
        /** ZXing's names for the [ScanFormat]s. Only here; everything else uses [ScanFormat]. */
        val ZXING_FORMATS: Map<BarcodeFormat, ScanFormat> = mapOf(
            BarcodeFormat.QR_CODE to ScanFormat.QR,
            BarcodeFormat.EAN_8 to ScanFormat.EAN_8,
            BarcodeFormat.EAN_13 to ScanFormat.EAN_13,
            BarcodeFormat.UPC_A to ScanFormat.UPC_A,
            BarcodeFormat.UPC_E to ScanFormat.UPC_E,
            BarcodeFormat.CODE_39 to ScanFormat.CODE_39,
            BarcodeFormat.CODE_93 to ScanFormat.CODE_93,
            BarcodeFormat.CODE_128 to ScanFormat.CODE_128,
            BarcodeFormat.ITF to ScanFormat.ITF,
            BarcodeFormat.CODABAR to ScanFormat.CODABAR,
            BarcodeFormat.RSS_14 to ScanFormat.GS1_DATABAR,
            BarcodeFormat.RSS_EXPANDED to ScanFormat.GS1_DATABAR_EXPANDED
        )

        private val QR_HINTS = hints(setOf(BarcodeFormat.QR_CODE))

        private fun hints(formats: Collection<BarcodeFormat>): Map<DecodeHintType, Any> = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to formats.toList(),
            DecodeHintType.TRY_HARDER to true
        )

        /** `null` for a format the app does not support. */
        fun toScan(result: Result): FieldValue.Scan? {
            val format = ZXING_FORMATS[result.barcodeFormat] ?: return null
            val bytes = if (format == ScanFormat.QR) qrBytes(result) else null
            return FieldValue.Scan(format, result.text, bytes)
        }

        /**
         * The QR's byte-mode segments, joined; `null` when there are none or when they are exactly the UTF-8
         * encoding of the text, so [FieldValue.Scan.bytes] is set only when it holds more than the text.
         */
        private fun qrBytes(result: Result): ByteArray? {
            val segments = result.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<*>
            val bytes = segments?.filterIsInstance<ByteArray>()?.takeIf { it.isNotEmpty() }
                ?.fold(ByteArray(0)) { all, segment -> all + segment }
            return bytes?.takeUnless { it.contentEquals(result.text.toByteArray(Charsets.UTF_8)) }
        }
    }
}
