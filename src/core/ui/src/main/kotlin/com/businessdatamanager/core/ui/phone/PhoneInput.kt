package com.businessdatamanager.core.ui.phone

import com.businessdatamanager.core.model.field.PhoneNumbers
import java.util.Locale

/**
 * What the user typed into a phone input control (`claude/main/field-types.md`, *Phone input control*).
 *
 * @property chosenRegion the country picked in the dropdown (case (b)); `null` while none was picked
 */
data class PhoneInputValue(val text: String = "", val chosenRegion: String? = null) {
    companion object {
        /** Digits (also native ones), `+`, spaces, brackets and dashes, as written on a business card. */
        fun accepts(char: Char): Boolean = char.isDigit() || char in FORMATTING

        private const val FORMATTING = "+ ()-\u00A0"
    }
}

/** How a [PhoneInputValue] reads. */
sealed interface PhoneResolution {
    data object Empty : PhoneResolution

    /**
     * A valid number, stored as [e164].
     *
     * @property regionCode the country it counts as used for the recent block; `null` if it cannot be told
     */
    data class Valid(val e164: String, val regionCode: String?) : PhoneResolution

    data object Invalid : PhoneResolution
}

/**
 * Reads [input] as the phone input control does: with `+` as an international number, after a country was picked as
 * that calling code followed by the typed digits (case (b)), otherwise in [defaultRegion] (case (a)).
 */
fun PhoneNumbers.resolve(input: PhoneInputValue, defaultRegion: String): PhoneResolution {
    val text = input.text.trim()
    val chosen = input.chosenRegion
    return when {
        text.isEmpty() -> PhoneResolution.Empty

        text.startsWith('+') || chosen == null ->
            toE164(text, defaultRegion)?.let { PhoneResolution.Valid(it, regionOf(it)) } ?: PhoneResolution.Invalid

        else -> withCallingCode(chosen, text)?.let { PhoneResolution.Valid(it, chosen) } ?: PhoneResolution.Invalid
    }
}

/**
 * The default region for numbers typed without `+` (`claude/main/field-types.md`, *Normalized phone numbers*): the
 * field's own, otherwise the region of the formatting [locale]; `ZZ` (unknown) when the locale has none, so only
 * international input or a picked country is valid.
 */
fun phoneDefaultRegion(fieldRegion: String?, locale: Locale): String =
    fieldRegion ?: locale.country.takeIf { it.length == 2 } ?: UNKNOWN_REGION

private const val UNKNOWN_REGION = "ZZ"
