package com.businessdatamanager.core.model.record

import org.junit.Assert.assertEquals
import org.junit.Test

/** The folding of record search (claude/features/records.md, *Search, sort and filters*). */
class SearchFoldingTest {
    @Test
    fun caseAndCompatibilityFormsAreFolded() {
        assertEquals("abc", SearchFolding.fold(" ＡbC ", foldDiacritics = false))
        assertEquals("café", SearchFolding.fold("CAFÉ", foldDiacritics = false))
    }

    @Test
    fun diacriticsAreRemovedOnlyWhenAsked() {
        assertEquals("cafe", SearchFolding.fold("Café", foldDiacritics = true))
        assertEquals("i", SearchFolding.fold("İ", foldDiacritics = true))
    }

    @Test
    fun turkishDottedAndDotlessIMatchEveryI() {
        listOf("\u0130STANBUL", "\u0131stanbul", "ISTANBUL", "istanbul").forEach { text ->
            assertEquals(text, "istanbul", SearchFolding.fold(text, foldDiacritics = false))
        }
    }

    @Test
    fun searchUsesTheSameFolding() {
        assertEquals("cafe", RecordSearch("CAFÉ", foldDiacritics = true).folded)
    }
}
