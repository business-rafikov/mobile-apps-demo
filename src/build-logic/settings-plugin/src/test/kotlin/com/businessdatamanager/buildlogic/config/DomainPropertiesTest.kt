package com.businessdatamanager.buildlogic.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainPropertiesTest {
    private val defaults = """
        domainId=master
        applicationId=com.example.dataapp.master
        appShortName=Sample
        domainModule=:domain:master
        domainRevision=0
        supportedLanguages=en
        supportEmail=support@example.com
        legalEffectiveDate=2026-09-30
        developerWhatsapp=sample.dev
        developerTelegram=sample_dev
        requiredForRelease=domainId,applicationId,supportEmail
    """.trimIndent()

    private fun errorsOf(overrides: String?, defaults: String = this.defaults): List<String> =
        try {
            DomainProperties.parse(defaults, overrides, CATALOG_TAGS)
            emptyList()
        } catch (e: DomainPropertiesException) {
            e.errors
        }

    @Test
    fun `defaults alone produce the sample configuration`() {
        val config = DomainProperties.parse(defaults, null)

        assertEquals("master", config.domainId)
        assertEquals(":domain:master", config.domainModule)
        assertEquals(listOf("en"), config.supportedLanguages)
    }

    @Test
    fun `overrides replace defaults and keep the rest`() {
        val config = DomainProperties.parse(defaults, "domainId=acme\nsupportedLanguages=en, sw ,ar,hi-Latn\n")

        assertEquals("acme", config.domainId)
        assertEquals(listOf("en", "sw", "ar", "hi-Latn"), config.supportedLanguages)
        assertEquals("com.example.dataapp.master", config.applicationId)
    }

    @Test
    fun `unknown override key fails`() {
        val errors = errorsOf("businesId=acme")

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("Unknown key 'businesId'"))
    }

    @Test
    fun `requiredForRelease cannot be overridden`() {
        assertTrue(errorsOf("requiredForRelease=").single().contains("must not be overridden"))
    }

    @Test
    fun `all format errors are reported together`() {
        val errors = errorsOf(
            """
            domainId=Acme-1
            applicationId=acme
            domainModule=:feature:x
            domainRevision=1000
            supportedLanguages=sw,not a tag,xx
            legalEffectiveDate=01.10.2026
            developerWhatsapp=@sample.dev
            developerTelegram=@sample_dev
            """.trimIndent(),
        )

        listOf(
            "'domainId'",
            "'applicationId'",
            "'domainModule'",
            "'domainRevision'",
            "must contain 'en'",
            "'not a tag'",
            "'xx', which is not in core/ui/src/main/assets/languages.json",
            "'legalEffectiveDate' must be yyyy-MM-dd",
            "'developerWhatsapp' must be a WhatsApp username",
            "'developerTelegram' must be a Telegram username",
        ).forEach { expected ->
            assertTrue("missing error containing $expected in $errors", errors.any { expected in it })
        }
    }

    @Test
    fun `valid developer contacts are accepted`() {
        listOf("abc", "a1_", "1a2", "_ab", "sample.dev_1", "a${"b".repeat(34)}", "wwwshop").forEach {
            assertEquals(it, emptyList<String>(), errorsOf("developerWhatsapp=$it"))
        }
        listOf("abcde", "Sample_Dev_1", "a${"b".repeat(31)}").forEach {
            assertEquals(it, emptyList<String>(), errorsOf("developerTelegram=$it"))
        }
    }

    @Test
    fun `invalid developer contacts fail`() {
        listOf(
            "ab",
            "a${"b".repeat(35)}",
            "123",
            "1_2.3",
            "Sample",
            "@sample",
            ".sample",
            "sample.",
            "www.shop",
            "sam-ple",
            "996555123456",
        ).forEach {
            assertEquals(it, 1, errorsOf("developerWhatsapp=$it").count { e -> "'developerWhatsapp'" in e })
        }
        listOf("abcd", "a${"b".repeat(32)}", "1abcde", "@abcde", "abcde_", "abc-de", "https://t.me/abcde").forEach {
            assertEquals(it, 1, errorsOf("developerTelegram=$it").count { e -> "'developerTelegram'" in e })
        }
    }

    @Test
    fun `placeholder passes validation but blocks release`() {
        val config = DomainProperties.parse(
            defaults,
            "domainId=acme\napplicationId=com.example.dataapp.acme\nsupportEmail=help@acme.example\n" +
                "developerWhatsapp=TODO\ndeveloperTelegram=TODO\n",
        )

        assertEquals(
            listOf(
                "'developerTelegram' is still the placeholder 'TODO'",
                "'developerWhatsapp' is still the placeholder 'TODO'",
            ),
            config.releaseBlockers(),
        )
    }

    @Test
    fun `empty value fails`() {
        assertTrue(errorsOf("supportEmail=").single().contains("'supportEmail' must not be empty"))
    }

    @Test
    fun `empty WhatsApp username means no WhatsApp contact`() {
        val config = DomainProperties.parse(defaults, "developerWhatsapp=")

        assertEquals("", config.values.getValue("developerWhatsapp"))
        assertEquals(emptyList<String>(), errorsOf("developerWhatsapp=", defaults.replace("=sample.dev", "=")))
    }

    @Test
    fun `empty Telegram username still fails`() {
        assertTrue(errorsOf("developerTelegram=").any { "'developerTelegram' must not be empty" in it })
    }

    @Test
    fun `requiredForRelease must reference defined keys`() {
        // defaults ends with the requiredForRelease line, so this appends to its list.
        val errors = errorsOf(null, "$defaults,typo")

        assertTrue(errors.single().contains("'typo'"))
    }

    @Test
    fun `release is blocked while required keys are missing or at their defaults`() {
        val config = DomainProperties.parse(defaults, "domainId=acme\napplicationId=com.example.dataapp.master\n")

        assertEquals(
            listOf(
                "'applicationId' in domain.properties still has the default value",
                "'supportEmail' is not set in domain.properties",
            ),
            config.releaseBlockers(),
        )
    }

    @Test
    fun `release is allowed when all required keys are overridden`() {
        val config = DomainProperties.parse(
            defaults,
            "domainId=acme\napplicationId=com.example.dataapp.acme\nsupportEmail=help@acme.example\n",
        )

        assertEquals(emptyList<String>(), config.releaseBlockers())
    }

    @Test
    fun `sample publisher details of the template block a release until they are replaced`() {
        val template = java.io.File("../../domain.defaults.properties.example").readText()
        val keys = listOf(
            "supportEmail",
            "legalCompanyName",
            "legalCompanyAddress",
            "legalGoverningLaw",
            "legalCourts",
            "legalLiabilityCap",
            "developerTelegram",
        )
        fun found(defaults: String, overrides: String? = null) =
            DomainProperties.parse(defaults, overrides).samplePublisherDetails(template)

        val problems = found(template)
        assertEquals(keys, problems.map { it.substringAfter("'").substringBefore("'") })
        assertTrue(problems.none { "acme" in it.lowercase() })

        val filled = keys.fold(template) { text, key -> text.replace(Regex("(?m)^$key=.*$"), "$key=real_value") }
        assertEquals(emptyList<String>(), found(filled))
        assertEquals(1, found(filled, "legalCourts=City, Country").size)
        assertEquals(keys.size - 1, found(template, "legalCourts=Sample Town").size)
    }

    @Test
    fun `the committed defaults template is valid`() {
        val text = java.io.File("../../domain.defaults.properties.example").readText()

        DomainProperties.parse(text, null)
    }

    @Test
    fun `defaults matching the template pass`() {
        assertEquals(emptyList<String>(), DomainProperties.checkDefaultsMatchTemplate(defaults, defaults))
    }

    @Test
    fun `defaults missing a template key or defining an extra key fail`() {
        val local = defaults.replace("developerTelegram=sample_dev", "oldKey=1")

        val errors = DomainProperties.checkDefaultsMatchTemplate(defaults, local)

        assertEquals(2, errors.size)
        assertTrue(errors[0].startsWith("'developerTelegram' is missing from domain.defaults.properties"))
        assertTrue(errors[1].startsWith("'oldKey' in domain.defaults.properties is not defined"))
    }

    @Test
    fun `defaults with a weakened requiredForRelease fail`() {
        val local = defaults.replace(
            "requiredForRelease=domainId,applicationId,supportEmail",
            "requiredForRelease=domainId",
        )

        val errors = DomainProperties.checkDefaultsMatchTemplate(defaults, local)

        assertEquals(1, errors.size)
        assertTrue(errors[0].startsWith("'requiredForRelease' in domain.defaults.properties must equal"))
    }

    @Test
    fun `target languages map to their resource qualifiers`() {
        assertEquals("fr", TargetLanguages.resourceQualifier("fr"))
        assertEquals("in", TargetLanguages.resourceQualifier("id"))
        assertEquals("b+fil", TargetLanguages.resourceQualifier("fil"))
        assertEquals("b+zh+Hans", TargetLanguages.resourceQualifier("zh-Hans"))
        assertEquals("b+hi+Latn", TargetLanguages.resourceQualifier("hi-Latn"))
        assertEquals("fa-rAF", TargetLanguages.resourceQualifier("fa-AF"))
        assertEquals("b+umb", TargetLanguages.resourceQualifier("umb"))
    }

    @Test
    fun `the committed catalog has 149 distinct languages and is the template's supportedLanguages`() {
        assertEquals(149, CATALOG_TAGS.distinct().size)
        val template = java.io.File("../../domain.defaults.properties.example").readText()
        val supported = Regex("(?m)^supportedLanguages=(.*)$").find(template)!!.groupValues[1].split(',').map(String::trim)
        assertEquals(CATALOG_TAGS.sorted(), supported.sorted())
    }

    private companion object {
        /** The committed language catalog, read from the Gradle root. */
        val CATALOG_TAGS: List<String> =
            TargetLanguages.parse(java.io.File("../../" + TargetLanguages.CATALOG_FILE).readText())
    }
}
