package com.businessdatamanager.core.model.record

import java.text.Normalizer
import java.util.Locale

/**
 * The locale-independent folding of record search (`claude/features/records.md`, *Search, sort and filters*): stores
 * keep the folded text of every search field, and the search text is folded the same way, so matching can run in the
 * database. Compatibility forms (full-width and half-width letters) are unified, the case is folded with the root
 * locale's rules, the Turkish dotted and dotless I (`İ`, `ı`) fold to `i` like `I`, and with [fold]'s `foldDiacritics`
 * combining marks are removed.
 */
object SearchFolding {
    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    /** `İ` lowercased with the root rules: `i` with a combining dot above. */
    private const val DOTTED_I = "i\u0307"
    private const val DOTLESS_I = '\u0131'

    fun fold(text: String, foldDiacritics: Boolean): String {
        val compatible = Normalizer.normalize(text.trim(), Normalizer.Form.NFKD)
        val plain = if (foldDiacritics) compatible.replace(COMBINING_MARKS, "") else compatible
        return Normalizer.normalize(plain, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            .replace(DOTTED_I, "i")
            .replace(DOTLESS_I, 'i')
    }
}
