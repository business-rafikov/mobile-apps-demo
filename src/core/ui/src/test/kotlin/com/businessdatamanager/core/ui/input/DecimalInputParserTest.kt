package com.businessdatamanager.core.ui.input

import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DecimalInputParserTest {
    private val english = DecimalInputParser(Locale.US)
    private val german = DecimalInputParser(Locale.GERMANY)
    private val french = DecimalInputParser(Locale.FRANCE)
    private val swiss = DecimalInputParser(Locale.forLanguageTag("de-CH"))
    private val arabic = DecimalInputParser(Locale.forLanguageTag("ar-EG"))
    private val indian = DecimalInputParser(Locale.forLanguageTag("en-IN"))

    @Test
    fun plainIntegersAndDecimals() {
        assertValue("42", english.parse("42"))
        assertValue("12.5", english.parse("12.5"))
        assertValue("12.5", german.parse("12,5"))
        assertValue("0.5", english.parse(".5"))
    }

    @Test
    fun keepsPrecisionExactly() {
        assertValue("0.1", english.parse("0.10"))
        assertValue("12345678901234567890.123456789", english.parse("12345678901234567890.123456789"))
    }

    @Test
    fun localeGroupingSeparators() {
        assertValue("1234567.89", english.parse("1,234,567.89"))
        assertValue("1234567.89", german.parse("1.234.567,89"))
        assertValue("1234567.89", french.parse("1\u202F234\u202F567,89"))
        assertValue("1234567.89", swiss.parse("1\u2019234\u2019567.89"))
        assertValue("10000000", indian.parse("1,00,00,000"))
    }

    @Test
    fun spacesAndApostrophesAlwaysGroup() {
        assertValue("1234", english.parse("1 234"))
        assertValue("1234567", german.parse("1'234'567"))
    }

    @Test
    fun theLocaleGroupingSeparatorWins() {
        assertValue("1234", english.parse("1,234"))
        assertValue("1234", german.parse("1.234"))
    }

    @Test
    fun dotOrCommaIsDecimalWhereGroupingCannotFit() {
        assertValue("1.5", english.parse("1,5"))
        assertValue("1.5", german.parse("1.5"))
        assertValue("1.25", french.parse("1.25"))
    }

    @Test
    fun foreignSeparatorWithThreeDigitsIsAmbiguous() {
        assertEquals(DecimalInput.Ambiguous, french.parse("1.234"))
    }

    @Test
    fun mixedSeparatorsReadStructurally() {
        assertValue("1234.5", english.parse("1.234,5"))
        assertValue("1234.5", german.parse("1,234.5"))
    }

    @Test
    fun minusSigns() {
        assertValue("-3.5", english.parse("-3.5"))
        assertValue("-3.5", english.parse("\u22123.5"))
        assertValue("-3.5", arabic.parse("\u061C-\u0663\u066B\u0665"))
        assertValue("3", english.parse("+3"))
    }

    @Test
    fun nativeDigits() {
        assertValue("1234.5", arabic.parse("\u0661\u066C\u0662\u0663\u0664\u066B\u0665"))
        assertValue("42", english.parse("\u0664\u0662"))
        assertValue("907", english.parse("\u096F\u0966\u096D"))
    }

    @Test
    fun invalidInput() {
        listOf("", " ", "-", "abc", "1e5", "12a", "1..5", "1.", "1,2,3", "1.234.5", "--1", "1-2", "1,234 567").forEach {
            assertEquals(it, DecimalInput.Invalid, english.parse(it))
        }
    }

    /** Compares numerically: the scale of the typed text is not part of the value (the field's scale applies). */
    private fun assertValue(expected: String, actual: DecimalInput) {
        val value = (actual as? DecimalInput.Value)?.value
        assertEquals("$actual", 0, value?.compareTo(BigDecimal(expected)) ?: -1)
    }
}
