package com.businessdatamanager.core.ui.search

import com.businessdatamanager.core.model.field.PhoneNumbers

/**
 * Searching contacts by name and phone number (`claude/features/capture.md`, *Selecting related records*): the name
 * matches like every other search ([TextSearch]); a search text of digits and phone formatting characters also matches
 * a stored E.164 number that contains its digits, its number normalized for [region], or, for a partial number, its
 * digits with the region's national prefix replaced by the calling code.
 */
class ContactSearch(private val text: TextSearch, private val phones: PhoneNumbers, private val region: String) {
    /** The last query with its [numbers], because a list matches every entry against the same one. */
    @Volatile
    private var last: Pair<String, List<String>> = "" to emptyList()

    fun matches(name: String, phone: String?, query: String): Boolean {
        if (text.matches(name, query)) return true
        val known = last.takeIf { it.first == query } ?: (query to numbers(query)).also { last = it }
        return phone != null && known.second.isNotEmpty() && phone.filter(Char::isDigit).let { stored ->
            known.second.any(stored::contains)
        }
    }

    /** The digits a stored number may contain to match [query]; empty when it is no phone number. */
    private fun numbers(query: String): List<String> {
        val digits = asciiDigits(query)
        if (digits.isEmpty() || !PHONE_TEXT.matches(query.trim())) return emptyList()
        return listOfNotNull(digits, phones.toE164(query, region)?.filter(Char::isDigit), withCallingCode(digits))
    }

    /** [digits] with the region's national prefix replaced by its calling code; `null` when that does not apply. */
    private fun withCallingCode(digits: String): String? {
        val prefix = phones.nationalPrefix(region)
        val callingCode = phones.supportedRegions().firstOrNull { it.code == region }?.callingCode
        return if (prefix != null && callingCode != null && digits.startsWith(prefix)) {
            "$callingCode${digits.removePrefix(prefix)}"
        } else {
            null
        }
    }

    private companion object {
        /** Digits in any script and the usual phone formatting characters. */
        val PHONE_TEXT = Regex("[\\p{Nd}+()\\-./\\s]+")

        const val DECIMAL = 10

        fun asciiDigits(text: String): String = text.mapNotNull { char ->
            Character.digit(char, DECIMAL).takeIf { it >= 0 }?.digitToChar()
        }.joinToString("")
    }
}
