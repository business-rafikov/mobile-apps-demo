package com.businessdatamanager.core.ui.language

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The language catalog puts every target language into a group and a country (claude/main/localization.md §2, §3). */
class LanguageGroupsTest {
    private val catalog = LanguageCatalog.parse(
        File("src/main/assets/${LanguageCatalog.ASSET}").readText(),
        File("src/main/assets/${LanguageCatalog.GROUPS_ASSET}").readText()
    )
    private val all = catalog.languages.map { it.tag }

    @Test
    fun everyLanguageIsInAGroup() {
        val grouped = catalog.groups(all).flatMap { it.second }.toSet()
        assertEquals(emptyList<String>(), all.filterNot { it in grouped })
    }

    @Test
    fun theGroupsFileHoldsExactlyTheLanguageGroups() {
        assertEquals(LanguageGroup.entries.map { it.id }.toSet(), catalog.groupMembers.keys)
        assertEquals(LanguageGroup.entries.size, catalog.groups(all).size)
    }

    @Test
    fun groupMembersAreCatalogLanguagesWithoutLatinVariants() {
        val bases = catalog.languages.filter { it.latinOf == null }.map { it.tag }.toSet()
        assertEquals(emptySet<String>(), catalog.groupMembers.values.flatten().toSet() - bases)
    }

    @Test
    fun everyLanguageHasCountriesAndEveryLatinVariantItsLanguage() {
        val (variants, bases) = catalog.languages.partition { it.latinOf != null }
        assertEquals(emptyList<String>(), bases.filter { it.countries.isEmpty() }.map { it.tag })
        assertEquals(emptyList<String>(), variants.filterNot { it.latinOf in all }.map { it.tag })
    }

    @Test
    fun countryLanguagesFollowTheShippedOrder() {
        val shipped = listOf("en", "hi", "ur", "ta", "hi-Latn", "ur-Latn", "fr")
        assertEquals(listOf("en", "hi", "hi-Latn", "ur", "ur-Latn", "ta"), catalog.languagesOf("IN", shipped))
        assertTrue(catalog.languagesOf("XX", shipped).isEmpty())
    }

    @Test
    fun theCountrySectionStartsWithEnglish() {
        val shipped = listOf("en", "fr", "sw", "ki", "hi")
        assertEquals(listOf("en", "sw", "ki"), catalog.countrySection("KE", shipped))
        assertEquals(listOf("en", "fr"), catalog.countrySection("FR", listOf("fr", "en")))
        assertEquals(listOf("en"), catalog.countrySection(null, shipped))
        assertEquals(listOf("en"), catalog.countrySection("XX", shipped))
    }

    @Test
    fun aLatinVariantIsInTheGroupsOfItsLanguage() {
        val groups = catalog.groups(listOf("zgh-Latn")).map { it.first }
        assertEquals(listOf(LanguageGroup.AFRICA_INDIGENOUS), groups)
    }
}
