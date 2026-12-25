package com.businessdatamanager.buildlogic.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalTextCheckTest {
    private val values = LegalTextCheck.PLACEHOLDER_KEYS.values.associateWith { "value" }

    private fun doc(version: String, text: String = "Text of [APP_NAME] by [COMPANY_NAME].") =
        "<!--\n  Version: $version\n  Placeholders: [NOT_SHOWN]\n-->\n\n# Title\n\n$text\n"

    private fun docs(version: String = "1.0") = mapOf("terms_of_use" to doc(version), "privacy_policy" to doc(version))

    private fun check(
        texts: Map<String, Map<String, String>>,
        supported: List<String> = listOf("en"),
        missing: Set<String> = emptySet(),
        values: Map<String, String> = this.values,
    ) = LegalTextCheck.check(texts, supported, missing, values)

    @Test
    fun completeAndMarkedLanguagesPass() {
        val texts = mapOf("en" to docs(), "de" to docs())
        assertEquals(emptyList<String>(), check(texts, listOf("en", "de", "fr"), missing = setOf("fr")))
    }

    @Test
    fun aLanguageWithoutTextsNeedsItsMarker() {
        val partly = mapOf("terms_of_use" to doc("1.0"))
        val problems = check(mapOf("en" to docs(), "de" to partly), listOf("de", "fr"))
        assertEquals(3, problems.size)
        assertTrue(problems[0].startsWith("de has no privacy_policy.md"))
        assertTrue(problems.drop(1).all { it.startsWith("fr has no ") })
    }

    @Test
    fun anOutdatedTranslationFailsUnlessItIsMarked() {
        val texts = mapOf("en" to docs("1.1"), "de" to docs("1.0"))
        assertEquals(2, check(texts, listOf("de")).count { "has version 1.0, the English text 1.1" in it })
        assertEquals(emptyList<String>(), check(texts, listOf("de"), missing = setOf("de")))
    }

    @Test
    fun everyShownPlaceholderNeedsAValue() {
        val texts = mapOf("en" to mapOf("terms_of_use" to doc("1.0", "[COURTS] [OTHER_THING] [COURTS] [link](x)")))
        assertEquals(
            listOf(
                "en/terms_of_use.md: [COURTS] has no value (legalCourts)",
                "en/terms_of_use.md uses the unknown placeholder [OTHER_THING]",
            ),
            check(texts, values = values - "legalCourts")
        )
    }

    @Test
    fun theListNamesTheMarkedLanguagesOnly() {
        val text = "# Missing\n\n- `de`: TODO(legal-translation)\n- `zh-Hans`: TODO(legal-translation)\n- `fr`: done\n"
        assertEquals(setOf("de", "zh-Hans"), LegalTextCheck.missing(text))
        assertEquals(1, check(mapOf("en" to docs()), missing = setOf("en")).size)
    }
}
