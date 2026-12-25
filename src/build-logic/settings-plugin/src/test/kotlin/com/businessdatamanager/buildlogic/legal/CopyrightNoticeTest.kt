package com.businessdatamanager.buildlogic.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CopyrightNoticeTest {
    private val values = mapOf("legalCompanyName" to "Example Ltd.", "supportEmail" to "info@example.com")

    @Test
    fun `fills every placeholder`() {
        val filled = CopyrightNotice.fill("(c) [YEAR] [COMPANY_NAME]\n[CONTACT_EMAIL]\n", values, 2030)
        assertEquals("(c) 2030 Example Ltd.\ninfo@example.com\n", filled)
    }

    @Test
    fun `leaves text without placeholders unchanged`() {
        assertEquals("All rights reserved.", CopyrightNotice.fill("All rights reserved.", values, 2030))
    }

    @Test
    fun `rejects an unknown placeholder`() {
        assertThrows(IllegalArgumentException::class.java) { CopyrightNotice.fill("[COMPANY_ADDRESS]", values, 2030) }
    }

    @Test
    fun `rejects a placeholder without a value`() {
        assertThrows(IllegalArgumentException::class.java) {
            CopyrightNotice.fill("[CONTACT_EMAIL]", values + ("supportEmail" to " "), 2030)
        }
    }

    @Test
    fun `the committed template uses only known placeholders`() {
        val template = generateSequence(java.io.File("").absoluteFile) { it.parentFile }
            .map { it.resolve(CopyrightNotice.TEMPLATE_FILE) }
            .first { it.isFile && it.parentFile.resolve("settings.gradle.kts").isFile }
        CopyrightNotice.fill(template.readText(), values, 2030)
    }
}
