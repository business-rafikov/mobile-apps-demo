package com.businessdatamanager.core.ui.language

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** Preselection and order of the shipped languages (claude/main/localization.md §2, §3). */
class AppLanguagesTest {
    private val shipped = listOf("en", "fr", "pt", "hi", "zh-Hans", "hi-Latn")

    @Test
    fun preselectsTheFirstShippedSystemLanguage() {
        val system = listOf(Locale.forLanguageTag("sw-KE"), Locale.forLanguageTag("fr-SN"))
        assertEquals("fr", AppLanguages.systemLanguage(system, shipped))
    }

    @Test
    fun matchesTheLanguageForAnyRegion() {
        assertEquals("pt", AppLanguages.systemLanguage(listOf(Locale.forLanguageTag("pt-AO")), shipped))
        assertEquals("zh-Hans", AppLanguages.systemLanguage(listOf(Locale.forLanguageTag("zh-CN")), shipped))
    }

    @Test
    fun choosesTheLatinTranscriptionOnlyForALatinSystemLanguage() {
        assertEquals("hi", AppLanguages.systemLanguage(listOf(Locale.forLanguageTag("hi-IN")), shipped))
        assertEquals("hi-Latn", AppLanguages.systemLanguage(listOf(Locale.forLanguageTag("hi-Latn-IN")), shipped))
    }

    @Test
    fun fallsBackToEnglish() {
        assertEquals("en", AppLanguages.systemLanguage(listOf(Locale.forLanguageTag("am-ET")), shipped))
        assertEquals("en", AppLanguages.systemLanguage(emptyList(), shipped))
    }

    @Test
    fun placesEachTranscriptionAfterItsLanguage() {
        assertEquals(
            listOf("en", "hi", "hi-Latn", "ta", "ta-Latn", "ur-Latn"),
            AppLanguages.ordered(listOf("en", "hi", "ta", "hi-Latn", "ta-Latn", "ur-Latn"))
        )
    }
}
