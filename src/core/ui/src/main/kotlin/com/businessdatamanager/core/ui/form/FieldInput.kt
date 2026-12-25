package com.businessdatamanager.core.ui.form

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What the user has entered in one field of a generated form, before it is read into a canonical value
 * (`claude/features/capture.md`, *Manual input*). Typed text is kept as typed, so an invalid entry is never lost;
 * everything else is already canonical (dates, option keys, scanned codes). `PHOTO` and `AUDIO` have no input here:
 * their files are handled by the photo and audio services.
 */
@Serializable
sealed interface FieldInput {
    /** `TEXT`, `MULTILINE`, `EMAIL`, `PHONE`. */
    @Serializable
    @SerialName("text")
    data class Text(val text: String = "") : FieldInput

    /**
     * `NUMBER`, `MONEY`, `PERCENT`: the typed number, read with the formatting locale.
     *
     * @property canonical [text] is in plain notation with `.` (as stored in drafts), not as typed
     */
    @Serializable
    @SerialName("number")
    data class Number(val text: String = "", val canonical: Boolean = false) : FieldInput

    /** `DATE` as ISO-8601 (`2026-10-06`). */
    @Serializable
    @SerialName("date")
    data class Date(val isoDate: String? = null) : FieldInput

    /** `DATETIME` as epoch milliseconds (UTC). */
    @Serializable
    @SerialName("datetime")
    data class DateTime(val epochMillis: Long? = null) : FieldInput

    @Serializable
    @SerialName("choice")
    data class Choice(val key: String? = null) : FieldInput

    @Serializable
    @SerialName("multi_choice")
    data class MultiChoice(val keys: Set<String> = emptySet()) : FieldInput

    /** `BOOLEAN`: `null` = Not set. */
    @Serializable
    @SerialName("boolean")
    data class Bool(val value: Boolean? = null) : FieldInput

    /** `PHONE_E164`: the phone input control. */
    @Serializable
    @SerialName("phone_e164")
    data class Phone(val text: String = "", val chosenRegion: String? = null) : FieldInput

    /**
     * `MSG_*`.
     *
     * @property kind `PHONE` or `USERNAME` as chosen in the selector; `null` = detected from the input
     * @property chosenRegion the country picked for a phone number
     */
    @Serializable
    @SerialName("messenger")
    data class Messenger(
        val text: String = "",
        // "kind" is the class discriminator of the JSON encoding (FormInputsCodec).
        @SerialName("contactKind") val kind: String? = null,
        val chosenRegion: String? = null,
        val workspace: String = "",
        val messengerName: String = ""
    ) : FieldInput

    /** `QR`, `BARCODE`: the scanned-code JSON, or `null` when there is no code. */
    @Serializable
    @SerialName("scan")
    data class Scan(val json: String? = null) : FieldInput
}
