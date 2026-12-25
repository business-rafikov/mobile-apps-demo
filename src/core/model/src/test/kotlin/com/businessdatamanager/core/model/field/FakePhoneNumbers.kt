package com.businessdatamanager.core.model.field

/**
 * Minimal stand-in for libphonenumber: accepts `+` followed by 8–15 digits, or a national number with a leading 0
 * for the regions below. Spaces, dashes and parentheses are ignored.
 */
class FakePhoneNumbers : PhoneNumbers {
    private val countryCodes = mapOf("DE" to "49", "US" to "1", "VN" to "84")

    override fun toE164(input: String, defaultRegion: String): String? {
        val compact = input.filterNot { it == ' ' || it == '-' || it == '(' || it == ')' }
        val international = when {
            compact.startsWith("+") -> compact
            compact.startsWith("0") -> countryCodes[defaultRegion]?.let { "+$it${compact.drop(1)}" }
            else -> null
        }
        return international?.takeIf { Regex("\\+[1-9][0-9]{7,14}").matches(it) }
    }

    override fun formatInternational(e164: String): String = e164

    override fun supportedRegions(): List<PhoneRegion> =
        countryCodes.map { (region, code) -> PhoneRegion(region, code.toInt()) }

    override fun regionOf(e164: String): String? = countryCodes.entries
        .firstOrNull { (_, code) -> e164.startsWith("+$code") }?.key

    override fun withCallingCode(regionCode: String, nationalInput: String): String? =
        countryCodes[regionCode]?.let { toE164("+$it${nationalInput.filter(Char::isDigit)}", regionCode) }
}
