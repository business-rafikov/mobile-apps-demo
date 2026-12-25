package com.businessdatamanager.feature.settings.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The licence data of the build as the page shows it (claude/main/architecture.md). */
@RunWith(RobolectricTestRunner::class)
class LicencesTest {
    private val items = Licences.parse(LICENCE_JSON)

    @Test
    fun theItemsAreSortedByNameWithTheirLicences() {
        assertEquals(listOf("Alpha", "beta", "Icons"), items.map { it.name })
        assertEquals(listOf("1.0", "4.19.1", null), items.map { it.version })
        assertEquals(listOf("Apache License 2.0", "BSD-3-Clause", "MIT License"), items.map { it.licenceNames })
    }

    @Test
    fun aLicenceHasItsTextOrOnlyALink() {
        assertEquals("Sample text", items.first().licences.single().text)
        val linked = items[1].licences
        assertEquals(listOf(null, null), linked.map { it.text })
        assertEquals(
            setOf("https://example.com/bsd", "https://example.com/other"),
            linked.mapNotNull {
                it.url
            }.toSet()
        )
    }

    @Test
    fun onlySecureLinksAreOffered() {
        assertEquals("https://example.com/alpha", items.first().website)
        assertNull("not a web page", items.last().website)
        assertNull(items.last().licences.single().url)
    }
}

internal val LICENCE_JSON = """
    {
      "libraries": [
        {"uniqueId": "a:beta", "artifactVersion": "4.19.1", "name": "beta", "developers": [], "funding": [],
          "licenses": ["BSD-3-Clause", "other"]},
        {"uniqueId": "a:alpha", "artifactVersion": "1.0", "name": "Alpha", "website": "https://example.com/alpha",
          "developers": [], "funding": [], "licenses": ["Apache-2.0"]},
        {"uniqueId": "a:icons", "name": "Icons", "website": "http://example.com", "developers": [], "funding": [],
          "licenses": ["icons-mit"]}
      ],
      "licenses": {
        "Apache-2.0": {"name": "Apache License 2.0", "url": "https://example.com/apache", "hash": "Apache-2.0",
          "content": "Sample text"},
        "BSD-3-Clause": {"name": "BSD-3-Clause", "url": "https://example.com/bsd", "hash": "BSD-3-Clause"},
        "other": {"name": "", "url": "https://example.com/other", "hash": "other"},
        "icons-mit": {"name": "MIT License", "url": "file:///LICENSE", "hash": "icons-mit", "content": "MIT sample"}
      }
    }
""".trimIndent()
