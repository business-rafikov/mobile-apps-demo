package com.businessdatamanager.core.model.field

/**
 * Phone-number parsing for `PHONE_E164` and phone-based messenger contacts (`claude/main/field-types.md`).
 * Implemented with libphonenumber outside this pure-Kotlin module (claude/main/field-types.md, *Normalized phone
 * numbers*); tests use fakes.
 */
interface PhoneNumbers {
    /**
     * Parses [input] and returns it in E.164 (e.g. `+4930123456`), or `null` if it is not a valid number.
     * [defaultRegion] (ISO 3166-1 alpha-2) is used for numbers entered without `+`.
     */
    fun toE164(input: String, defaultRegion: String): String?

    /** Formats a valid E.164 number for display, e.g. `+49 30 123456`. */
    fun formatInternational(e164: String): String

    /** Every region the parser supports, with its calling code; the country list of the phone input control. */
    fun supportedRegions(): List<PhoneRegion>

    /** The region a valid E.164 number belongs to, or `null` if it cannot be told (e.g., non-geographic numbers). */
    fun regionOf(e164: String): String?

    /**
     * The calling code of [regionCode] followed by the digits of [nationalInput], in E.164, or `null` if that is not a
     * valid number (`claude/main/field-types.md`, *Phone input control*, case (b)). The digits are taken as they
     * are: a national prefix the user left in makes the number invalid.
     */
    fun withCallingCode(regionCode: String, nationalInput: String): String?

    /**
     * The national (trunk) prefix of [regionCode] that national numbers start with, e.g. `8` for `RU` and `0` for
     * `GB`; `null` when the region has none or is unknown. Used by the phone search of contacts
     * (`claude/features/capture.md`, *Selecting related records*).
     */
    fun nationalPrefix(regionCode: String): String? = null
}

/** A region of the phone input control's country list: ISO 3166-1 alpha-2 code and calling code (`7` for `RU`). */
data class PhoneRegion(val code: String, val callingCode: Int)
