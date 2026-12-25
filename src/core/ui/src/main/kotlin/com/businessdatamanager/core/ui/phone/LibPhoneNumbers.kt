package com.businessdatamanager.core.ui.phone

import android.content.Context
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.PhoneRegion
import io.michaelrocks.libphonenumber.android.NumberParseException
import io.michaelrocks.libphonenumber.android.PhoneNumberUtil
import io.michaelrocks.libphonenumber.android.Phonenumber.PhoneNumber

/**
 * [PhoneNumbers] with libphonenumber (`claude/main/field-types.md`, *Normalized phone numbers*): on the device, with
 * its bundled metadata, never online. Loading the metadata is slow, so create one instance per process and use it off
 * the main thread first.
 */
class LibPhoneNumbers private constructor(private val util: PhoneNumberUtil) : PhoneNumbers {
    private val regions: List<PhoneRegion> by lazy {
        util.supportedRegions.map { PhoneRegion(it, util.getCountryCodeForRegion(it)) }.sortedBy { it.code }
    }

    override fun toE164(input: String, defaultRegion: String): String? =
        parse(input, defaultRegion)?.let { util.format(it, PhoneNumberUtil.PhoneNumberFormat.E164) }

    override fun formatInternational(e164: String): String =
        parse(e164, UNKNOWN_REGION)?.let { util.format(it, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL) } ?: e164

    override fun supportedRegions(): List<PhoneRegion> = regions

    override fun nationalPrefix(regionCode: String): String? =
        util.getNddPrefixForRegion(regionCode, true)?.takeIf { it.isNotEmpty() }

    override fun regionOf(e164: String): String? = parse(e164, UNKNOWN_REGION)
        ?.let(util::getRegionCodeForNumber)
        ?.takeIf { it != UNKNOWN_REGION && it != NON_GEOGRAPHIC_REGION }

    override fun withCallingCode(regionCode: String, nationalInput: String): String? {
        val callingCode = util.getCountryCodeForRegion(regionCode)
        // Native digits count like ASCII digits (claude/main/localization.md §6); every other character is dropped.
        val digits = nationalInput.filter(Char::isDigit).map { Character.digit(it, RADIX) }.joinToString("")
        val candidate = "+$callingCode$digits"
        // The digits are taken literally: libphonenumber must not reinterpret them (e.g., strip a national prefix).
        return candidate.takeIf { callingCode != 0 && digits.isNotEmpty() && toE164(it, regionCode) == it }
    }

    private fun parse(input: String, region: String): PhoneNumber? = try {
        util.parse(input, region).takeIf(util::isValidNumber)
    } catch (_: NumberParseException) {
        null
    }

    companion object {
        private const val RADIX = 10
        private const val UNKNOWN_REGION = "ZZ"
        private const val NON_GEOGRAPHIC_REGION = "001"

        fun create(context: Context): LibPhoneNumbers =
            LibPhoneNumbers(PhoneNumberUtil.createInstance(context.applicationContext))
    }
}
