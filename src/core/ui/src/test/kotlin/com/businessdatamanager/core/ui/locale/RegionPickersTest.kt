package com.businessdatamanager.core.ui.locale

import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.ui.search.TextSearch
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The formatting locale and the country and currency lists (`claude/main/localization.md` §3). */
@RunWith(RobolectricTestRunner::class)
class RegionPickersTest {
    private val english = Locale.ENGLISH
    private val search = TextSearch(english, foldDiacritics = true)

    @Test
    fun theRegionReplacesOnlyTheRegionOfTheLanguage() {
        assertEquals("sw-KE", Locale.forLanguageTag("sw").withRegion("KE").toLanguageTag())
        assertEquals("hi-Latn-NP", Locale.forLanguageTag("hi-Latn-IN").withRegion("NP").toLanguageTag())
        assertEquals("pt-BR", Locale.forLanguageTag("pt-BR").withRegion(null).toLanguageTag())
    }

    @Test
    fun countriesAreFoundByNameWithoutAccentsAndByCode() {
        val entries = regionEntries(english, search)
        val ivoryCoast = entries.single { it.key == "CI" }
        assertTrue(ivoryCoast.matches("cote d"))
        assertTrue(entries.single { it.key == "KE" }.matches("ke"))
        assertFalse(entries.single { it.key == "DE" }.matches("ke"))
    }

    @Test
    fun onlyCurrenciesInUseAreOffered() {
        val codes = currentCurrencies().map { it.currencyCode }
        assertTrue(codes.containsAll(listOf("EUR", "KES", "INR", "JPY", "KWD")))
        assertTrue(codes.none { it in listOf("DEM", "FRF", "XAU", "XXX", "XTS") })
    }

    @Test
    fun currenciesAreFoundByNameAndCode() {
        val resources = ApplicationProvider.getApplicationContext<android.content.Context>().resources
        val shilling = currencyEntries(resources, english, search).single { it.key == "KES" }
        assertEquals("Kenyan Shilling (KES)", shilling.label)
        assertTrue(shilling.matches("kenya"))
        assertTrue(shilling.matches("kes"))
    }
}
