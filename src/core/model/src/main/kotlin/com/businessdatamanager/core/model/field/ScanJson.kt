package com.businessdatamanager.core.model.field

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The stored JSON of `QR` and `BARCODE` fields (`claude/main/field-types.md`, *Scanned codes*):
 * `{"format": "<ScanFormat name>", "text": "<decoded text>"}`, plus `"bytes": "<Base64>"` only when
 * [FieldValue.Scan.bytes] is set. Domains store this string in `domain.db` and backups; common code never adds
 * anything else to it.
 */
object ScanJson {
    private const val FORMAT = "format"
    private const val TEXT = "text"
    private const val BYTES = "bytes"
    private val KEYS = setOf(FORMAT, TEXT, BYTES)

    /** Longest possible QR text: 7089 numeric characters (version 40, level L). */
    const val MAX_QR_TEXT_LENGTH = 7089

    /** Longest possible QR byte-mode content: 2953 bytes (version 40, level L). */
    const val MAX_QR_BYTES = 2953

    /** Sanity limit for linear barcodes; real ones hold far less (GS1 DataBar Expanded: 74 digits). */
    const val MAX_LINEAR_TEXT_LENGTH = 256

    fun encode(value: FieldValue.Scan): String = buildJsonObject {
        put(FORMAT, value.format.name)
        put(TEXT, value.text)
        value.bytes?.let { put(BYTES, Base64.getEncoder().encodeToString(it)) }
    }.toString()

    /**
     * Parses stored JSON; `null` when it is not an object with a known `format`, a string `text` and an optional
     * Base64 `bytes`, and nothing else.
     */
    fun decode(json: String): FieldValue.Scan? {
        val obj = (runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject)
            ?.takeIf { KEYS.containsAll(it.keys) }
        val format = obj?.string(FORMAT)?.let { name -> ScanFormat.entries.firstOrNull { it.name == name } }
        val text = obj?.string(TEXT)
        // A present "bytes" must be valid Base64; an absent one means no bytes.
        val bytes = obj?.get(BYTES)?.let { obj.string(BYTES)?.let(::base64OrNull) ?: INVALID }
        return if (format != null && text != null && bytes !== INVALID) FieldValue.Scan(format, text, bytes) else null
    }

    private val INVALID = ByteArray(0)

    private fun base64OrNull(value: String): ByteArray? = runCatching { Base64.getDecoder().decode(value) }.getOrNull()

    private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
}
