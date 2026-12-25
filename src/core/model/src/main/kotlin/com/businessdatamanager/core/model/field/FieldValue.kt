package com.businessdatamanager.core.model.field

import com.businessdatamanager.core.model.field.messenger.MessengerContact
import java.math.BigDecimal
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate

/**
 * A canonical field value (`claude/main/field-types.md`, `claude/main/localization.md` §1): locale-independent,
 * never formatted. A field without a value has no entry in [RecordValues]; that is `null` in the spec (e.g., a
 * `BOOLEAN` that is not set). `PHOTO` and `AUDIO` have no value: their files are linked by `recordId`.
 */
sealed interface FieldValue {
    /** `TEXT`, `MULTILINE`, `EMAIL`. Always Unicode NFC (`claude/main/localization.md` §1); create it with [of]. */
    @ConsistentCopyVisibility
    data class Text private constructor(val value: String) : FieldValue {
        companion object {
            fun of(raw: String): Text = Text(Normalizer.normalize(raw, Normalizer.Form.NFC))
        }
    }

    /** `NUMBER`, `MONEY` and `PERCENT` (in percentage points: `19.5` = 19.5 %). */
    data class Decimal(val value: BigDecimal) : FieldValue

    /** `DATE`: a business date. */
    data class Date(val value: LocalDate) : FieldValue

    /** `DATETIME`: an event, UTC. */
    data class DateTime(val value: Instant) : FieldValue

    /** `CHOICE`: one stable option key. */
    data class Choice(val key: String) : FieldValue

    /** `MULTI_CHOICE`: the selected option keys. No selection is an empty set, never a missing value. */
    data class MultiChoice(val keys: Set<String>) : FieldValue

    /** `BOOLEAN`: Yes or No. "Not set" is the missing value. */
    data class Bool(val value: Boolean) : FieldValue

    /** `PHONE` (as entered) and `PHONE_E164` (E.164, e.g. `+4930123456`). */
    data class Phone(val value: String) : FieldValue

    /**
     * `QR` and `BARCODE`: one scanned code (`claude/main/field-types.md`, *Scanned codes*). Stored as JSON (see
     * `ScanJson`).
     *
     * @property format the symbology; `QR` for a `QR` field, a linear format for a `BARCODE` field
     * @property text the decoded text exactly as read, never normalized or trimmed
     * @property bytes the QR's byte-mode content, only when it holds more than the UTF-8 encoding of [text]
     *   (binary data, another character set, mixed modes); always `null` for linear formats
     */
    class Scan(val format: ScanFormat, val text: String, bytes: ByteArray? = null) : FieldValue {
        private val content: ByteArray? = bytes?.copyOf()

        /** A copy of the stored bytes; the value itself stays immutable. */
        val bytes: ByteArray? get() = content?.copyOf()

        override fun equals(other: Any?): Boolean = other is Scan && format == other.format && text == other.text &&
            content.contentEquals(other.content)

        override fun hashCode(): Int = (format.hashCode() * 31 + text.hashCode()) * 31 + content.contentHashCode()

        /** Never contains the content: QR content can be secret (`claude/main/privacy-legal.md`). */
        override fun toString(): String = "Scan(format=$format, text=${text.length} chars, bytes=${content?.size})"
    }

    /** All `MSG_*` types, already normalized (see `MessengerContactNormalizer`). */
    data class Messenger(val contact: MessengerContact) : FieldValue
}

/** The values of one record or draft, keyed by field. Missing key = no value. */
typealias RecordValues = Map<FieldId, FieldValue>
