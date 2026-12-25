package com.businessdatamanager.feature.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportPasswordTest {
    @Test
    fun generatedPasswordsAreStrongAndEasyToRead() {
        val password = ExportPassword.generate()
        assertEquals(16, password.length)
        assertTrue(password.none { it in "0Oo1Il" })
        assertNotEquals(password, ExportPassword.generate())
        repeat(100) { assertEquals(PasswordStrength.STRONG, ExportPassword.strength(ExportPassword.generate())) }
    }

    @Test
    fun strengthGrowsWithLengthAndKindsOfCharacters() {
        mapOf(
            "" to PasswordStrength.WEAK,
            "sample" to PasswordStrength.WEAK,
            "samplepw" to PasswordStrength.WEAK,
            "aaaaaaaaaaaaaaaaaaaa" to PasswordStrength.WEAK,
            "Sample12" to PasswordStrength.MEDIUM,
            "samplephrase" to PasswordStrength.MEDIUM,
            "Sample-phrase1" to PasswordStrength.STRONG,
            "a longer sample phrase" to PasswordStrength.STRONG
        ).forEach { (password, strength) -> assertEquals(password, strength, ExportPassword.strength(password)) }
    }
}
