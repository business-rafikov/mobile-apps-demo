package com.businessdatamanager.core.ui.search

import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSearchTest {
    private val folding = TextSearch(Locale.GERMANY, foldDiacritics = true)
    private val exact = TextSearch(Locale.GERMANY, foldDiacritics = false)

    @Test
    fun emptyQueryMatchesEverything() {
        assertTrue(folding.matches("\u00D6sterreich", ""))
    }

    @Test
    fun matchesAnywhereIgnoringCase() {
        assertTrue(folding.matches("Vereinigtes K\u00F6nigreich", "K\u00D6NIG"))
    }

    @Test
    fun diacriticsFoldOnlyWhenTheSettingIsOn() {
        assertTrue(folding.matches("\u00D6sterreich", "oster"))
        assertFalse(exact.matches("\u00D6sterreich", "oster"))
        assertTrue(exact.matches("\u00D6sterreich", "\u00F6ster"))
    }

    @Test
    fun decomposedInputMatchesComposedNames() {
        assertTrue(exact.matches("\u00D6sterreich", "O\u0308ster"))
    }

    @Test
    fun fullWidthLettersMatchHalfWidth() {
        assertTrue(exact.matches("Japan", "\uFF4A\uFF41\uFF50"))
    }

    @Test
    fun usesTheLocaleCaseRules() {
        val turkish = TextSearch(Locale.forLanguageTag("tr"), foldDiacritics = false)

        assertTrue(turkish.matches("\u0130STANBUL", "istanbul"))
    }
}
