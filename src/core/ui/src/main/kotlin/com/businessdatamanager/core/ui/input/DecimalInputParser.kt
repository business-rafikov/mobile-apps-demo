package com.businessdatamanager.core.ui.input

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.ParsePosition
import java.util.Locale

/** Result of parsing a typed number (`claude/main/localization.md` §6, *Input parsing*). */
sealed interface DecimalInput {
    data class Value(val value: BigDecimal) : DecimalInput

    /** Not a number: letters, misplaced signs or separators, grouping with the wrong group sizes. */
    data object Invalid : DecimalInput

    /** Could be read in two ways (e.g., `1.234` where `.` is not a separator of the locale); never guessed. */
    data object Ambiguous : DecimalInput
}

/**
 * Parses numbers as users type them in the formatting [locale] (`claude/main/localization.md` §6): the locale's decimal
 * and grouping separators and minus sign (also U+2212), native and ASCII digits, and `.` or `,` as the decimal
 * separator where that is unambiguous. Spaces and apostrophes are accepted as grouping separators. The result is
 * exact: it never passes through binary floating point.
 */
class DecimalInputParser(locale: Locale) {
    private val symbols = NumberSymbols(DecimalFormatSymbols.getInstance(locale))

    fun parse(input: String): DecimalInput {
        val text = input.filterNot(symbols::isBidiMark).trim()
        val negative = text.firstOrNull()?.let(symbols::isMinus) == true
        val unsigned = (if (negative || text.startsWith('+')) text.drop(1) else text).trimStart()
        return when (val number = tokenize(unsigned)?.let(::interpret)) {
            null -> DecimalInput.Invalid
            AMBIGUOUS -> DecimalInput.Ambiguous
            else -> toBigDecimal(if (negative) "-$number" else number)
        }
    }

    /** Splits into digit runs (ASCII) and the separators between them; `null` for any other character. */
    private fun tokenize(text: String): Tokens? {
        val groups = mutableListOf(StringBuilder())
        val separators = mutableListOf<Char>()
        var valid = text.isNotEmpty()
        for (char in text) {
            when {
                char.isDigit() -> groups.last().append(Character.digit(char, RADIX))

                symbols.isSeparator(char) -> {
                    separators += char
                    groups += StringBuilder()
                }

                else -> valid = false
            }
        }
        val digits = groups.map { it.toString() }
        // Every separator stands between two digits, except a leading decimal separator (".5").
        valid = valid && digits.last().isNotEmpty() && digits.drop(1).none { it.isEmpty() }
        return if (valid) Tokens(digits, separators) else null
    }

    /** The number in plain ASCII notation, [AMBIGUOUS], or `null` if invalid. */
    private fun interpret(tokens: Tokens): String? {
        val (groups, separators) = tokens
        if (separators.isEmpty()) return groups.single()
        val last = separators.last()
        val earlier = separators.dropLast(1)
        return when {
            // "1 234 567", "1,234,567": the same separator more than once can only be grouping.
            earlier.any { symbols.same(it, last) } ->
                grouped(groups).takeIf { separators.all { symbols.same(it, last) } && symbols.canGroup(last) }

            // "1.234,5": grouping before a different decimal separator.
            earlier.isNotEmpty() -> decimal(groups.dropLast(1), groups.last()).takeIf {
                symbols.canBeDecimal(last) && earlier.all { symbols.canGroup(it) && symbols.same(it, earlier.first()) }
            }

            else -> single(groups, last)
        }
    }

    /** Exactly one separator: [groups] has two parts. */
    private fun single(groups: List<String>, separator: Char): String? {
        val (integer, fraction) = groups
        val validGrouping = integer.length in 1..MAX_FIRST_GROUP && fraction.length == GROUP
        val asDecimal = "${integer.ifEmpty { "0" }}.$fraction"
        return when {
            symbols.isDecimal(separator) -> asDecimal

            symbols.isAlwaysGrouping(separator) -> if (validGrouping) grouped(groups) else null

            // The locale's own grouping separator: grouping where the groups fit, else read as decimal ("1.5" in de).
            symbols.isLocaleGrouping(separator) -> if (validGrouping) grouped(groups) else asDecimal

            // "." or "," that the locale does not use: decimal, unless it could also be grouping ("1.234").
            else -> if (validGrouping) AMBIGUOUS else asDecimal
        }
    }

    private fun grouped(groups: List<String>): String? = groups.takeIf(::validGroups)?.joinToString("")

    private fun decimal(integerGroups: List<String>, fraction: String): String? =
        integerGroups.takeIf(::validGroups)?.let { "${it.joinToString("")}.$fraction" }

    /** First group 1–3 digits, last group 3, middle groups 2 or 3 (Indian lakh grouping `1,00,000`). */
    private fun validGroups(groups: List<String>): Boolean = groups.first().length in 1..MAX_FIRST_GROUP &&
        groups.last().length == GROUP &&
        groups.drop(1).dropLast(1).all { it.length == INDIAN_GROUP || it.length == GROUP }

    private fun toBigDecimal(plain: String): DecimalInput {
        val format = DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.ROOT)).apply {
            isParseBigDecimal = true
            isGroupingUsed = false
        }
        val position = ParsePosition(0)
        val parsed = format.parse(plain, position) as? BigDecimal
        return if (parsed != null && position.index == plain.length) {
            DecimalInput.Value(parsed)
        } else {
            DecimalInput.Invalid
        }
    }

    private data class Tokens(val groups: List<String>, val separators: List<Char>)

    private companion object {
        const val RADIX = 10
        const val GROUP = 3
        const val INDIAN_GROUP = 2
        const val MAX_FIRST_GROUP = 3
        const val AMBIGUOUS = "ambiguous"
    }
}

/** Which characters are signs and separators in a locale, plus the ones accepted in every locale. */
private class NumberSymbols(locale: DecimalFormatSymbols) {
    private val decimalSeparator = locale.decimalSeparator
    private val groupingSeparator = locale.groupingSeparator
    private val minusSign = locale.minusSign

    fun isBidiMark(char: Char) = char in BIDI_MARKS

    fun isMinus(char: Char) = char == '-' || char == MINUS_SIGN || char == minusSign

    fun isSeparator(char: Char) = isDecimal(char) || isLocaleGrouping(char) || isAlwaysGrouping(char) ||
        char in ASCII_SEPARATORS

    fun isDecimal(char: Char) = char == decimalSeparator || char == ARABIC_DECIMAL

    fun isLocaleGrouping(char: Char) = char == groupingSeparator

    fun isAlwaysGrouping(char: Char) = char in SPACES || char in APOSTROPHES || char == ARABIC_GROUPING

    fun canGroup(char: Char) = isAlwaysGrouping(char) || isLocaleGrouping(char) || char in ASCII_SEPARATORS

    fun canBeDecimal(char: Char) = isDecimal(char) || char in ASCII_SEPARATORS

    /** All spaces count as one grouping separator, like all apostrophes. */
    fun same(first: Char, second: Char) = first == second || (first in SPACES && second in SPACES) ||
        (first in APOSTROPHES && second in APOSTROPHES)

    private companion object {
        const val MINUS_SIGN = '\u2212'
        const val ARABIC_DECIMAL = '\u066B'
        const val ARABIC_GROUPING = '\u066C'
        val ASCII_SEPARATORS = setOf('.', ',')
        val SPACES = setOf(' ', '\u00A0', '\u202F', '\u2009')
        val APOSTROPHES = setOf('\'', '\u2019')

        /** Direction marks that RTL locales put around signs and numbers. */
        val BIDI_MARKS = setOf('\u200E', '\u200F', '\u061C', '\u2066', '\u2067', '\u2068', '\u2069')
    }
}
