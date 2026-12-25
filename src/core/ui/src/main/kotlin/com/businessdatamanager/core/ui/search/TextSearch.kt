package com.businessdatamanager.core.ui.search

import java.text.Normalizer
import java.util.Locale

/**
 * Matching of a typed search text against shown names (`claude/main/localization.md` §5, *Search*): Unicode
 * normalization, the [locale]'s case rules, full-width/half-width folding, and with [foldDiacritics] (the
 * "Diacritic-insensitive search" setting) letters match without their accents. Matches anywhere in the name.
 */
class TextSearch(private val locale: Locale, private val foldDiacritics: Boolean) {
    /** The last query, because a list matches every entry against the same one. */
    @Volatile
    private var last = "" to ""

    fun matches(candidate: String, query: String): Boolean {
        val needle = needle(query)
        return needle.isEmpty() || normalize(candidate).contains(needle)
    }

    private fun needle(query: String): String {
        val known = last
        return if (known.first == query) known.second else normalize(query).also { last = query to it }
    }

    fun normalize(text: String): String {
        val compatible = Normalizer.normalize(text.trim(), Normalizer.Form.NFKD)
        val folded = if (foldDiacritics) compatible.replace(COMBINING_MARKS, "") else compatible
        return Normalizer.normalize(folded, Normalizer.Form.NFC).lowercase(locale)
    }

    private companion object {
        val COMBINING_MARKS = Regex("\\p{Mn}+")
    }
}
