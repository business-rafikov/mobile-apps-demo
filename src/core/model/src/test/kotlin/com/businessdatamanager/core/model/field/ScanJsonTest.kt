package com.businessdatamanager.core.model.field

import com.businessdatamanager.core.model.text.TextRes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanJsonTest {
    private val validator = RecordValidator(FakePhoneNumbers())
    private val qrField = FieldDefinition(FieldId("qr"), TextRes(1), FieldType.QR)
    private val barcodeField = FieldDefinition(FieldId("item"), TextRes(2), FieldType.BARCODE)

    private fun keys(json: String) = (Json.parseToJsonElement(json) as JsonObject).keys

    @Test
    fun storesFormatAndTextExactly() {
        val text = "  WIFI:S:Office;P:\"quoted\";;\n\u00e9 e\u0301 "
        val json = ScanJson.encode(FieldValue.Scan(ScanFormat.QR, text))
        assertEquals(setOf("format", "text"), keys(json))
        assertTrue(json.contains("\"format\":\"QR\""))
        // Round trip keeps whitespace and does not NFC-normalize.
        assertEquals(FieldValue.Scan(ScanFormat.QR, text), ScanJson.decode(json))
    }

    @Test
    fun storesBytesAsBase64() {
        val bytes = byteArrayOf(0, -23, 127, -1)
        val json = ScanJson.encode(FieldValue.Scan(ScanFormat.QR, "\u00e9", bytes))
        assertEquals(setOf("format", "text", "bytes"), keys(json))
        assertTrue(json.contains("\"bytes\":\"AOl//w==\""))
        assertArrayEquals(bytes, ScanJson.decode(json)?.bytes)
    }

    @Test
    fun linearFormatsRoundTrip() {
        ScanFormat.LINEAR.forEach {
            val value = FieldValue.Scan(it, "4006381333931")
            assertEquals(value, ScanJson.decode(ScanJson.encode(value)))
        }
    }

    @Test
    fun rejectsOtherJson() {
        assertNull(ScanJson.decode("""{"raw": "a"}"""))
        // ZXing's format name is never stored: only `QR` is a valid format.
        assertNull(ScanJson.decode("""{"format": "QR_CODE", "text": "a"}""")) // never valid
        assertNull(ScanJson.decode("""{"format": "QR", "text": 5}"""))
        assertNull(ScanJson.decode("""{"format": "QR"}"""))
        assertNull(ScanJson.decode("""{"format": "QR", "text": "a", "kind": "URL"}"""))
        assertNull(ScanJson.decode("""{"format": "QR", "text": "a", "bytes": "%%%"}"""))
        assertNull(ScanJson.decode("""{"format": "QR", "text": "a", "bytes": null}"""))
        assertNull(ScanJson.decode("""["QR"]"""))
        assertNull(ScanJson.decode("not json"))
    }

    @Test
    fun valueIsImmutableAndNeverPrintsContent() {
        val bytes = byteArrayOf(1, 2)
        val value = FieldValue.Scan(ScanFormat.QR, "secret", bytes)
        bytes[0] = 9
        value.bytes!![1] = 9
        assertArrayEquals(byteArrayOf(1, 2), value.bytes)
        assertFalse(value.toString().contains("secret"))
    }

    @Test
    fun qrValidation() {
        fun errors(value: FieldValue) = validator.validateField(qrField, mapOf(qrField.id to value), "DE", null)
        fun qr(text: String, bytes: ByteArray? = null) = FieldValue.Scan(ScanFormat.QR, text, bytes)
        assertTrue(errors(qr("x")).isEmpty())
        assertTrue(errors(qr("1".repeat(ScanJson.MAX_QR_TEXT_LENGTH))).isEmpty())
        assertTrue(errors(qr("x", ByteArray(ScanJson.MAX_QR_BYTES))).isEmpty())
        assertEquals(listOf(ValidationError.INVALID_QR), errors(qr("")))
        assertEquals(listOf(ValidationError.INVALID_QR), errors(qr("1".repeat(ScanJson.MAX_QR_TEXT_LENGTH + 1))))
        assertEquals(listOf(ValidationError.INVALID_QR), errors(qr("x", ByteArray(0))))
        assertEquals(listOf(ValidationError.INVALID_QR), errors(qr("x", ByteArray(ScanJson.MAX_QR_BYTES + 1))))
        assertEquals(listOf(ValidationError.INVALID_QR), errors(FieldValue.Scan(ScanFormat.EAN_13, "x")))
        assertEquals(listOf(ValidationError.WRONG_VALUE_TYPE), errors(FieldValue.Text.of("x")))
    }

    @Test
    fun barcodeValidation() {
        fun errors(value: FieldValue, field: FieldDefinition = barcodeField) =
            validator.validateField(field, mapOf(field.id to value), "DE", null)
        fun code(format: ScanFormat, text: String = "123", bytes: ByteArray? = null) =
            FieldValue.Scan(format, text, bytes)
        ScanFormat.LINEAR.forEach { assertTrue(errors(code(it)).isEmpty()) }
        assertTrue(errors(code(ScanFormat.CODE_128, "1".repeat(ScanJson.MAX_LINEAR_TEXT_LENGTH))).isEmpty())
        assertEquals(listOf(ValidationError.INVALID_BARCODE), errors(code(ScanFormat.QR)))
        assertEquals(listOf(ValidationError.INVALID_BARCODE), errors(code(ScanFormat.CODE_128, "")))
        assertEquals(
            listOf(ValidationError.INVALID_BARCODE),
            errors(code(ScanFormat.CODE_128, "1".repeat(ScanJson.MAX_LINEAR_TEXT_LENGTH + 1)))
        )
        assertEquals(listOf(ValidationError.INVALID_BARCODE), errors(code(ScanFormat.CODE_128, bytes = byteArrayOf(1))))

        val eanOnly = barcodeField.copy(constraints = FieldConstraints(barcodeFormats = setOf(ScanFormat.EAN_13)))
        assertTrue(errors(code(ScanFormat.EAN_13), eanOnly).isEmpty())
        assertEquals(listOf(ValidationError.BARCODE_FORMAT_NOT_ALLOWED), errors(code(ScanFormat.CODE_128), eanOnly))
    }
}
