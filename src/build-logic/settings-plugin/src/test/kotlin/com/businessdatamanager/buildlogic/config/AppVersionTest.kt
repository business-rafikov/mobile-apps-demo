package com.businessdatamanager.buildlogic.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppVersionTest {
    private fun version(major: Int, minor: Int, patch: Int) =
        "commonMajor=$major\ncommonMinor=$minor\ncommonPatch=$patch\n"

    @Test
    fun `computes the documented example`() {
        assertEquals(AppVersion("1.4.2-acme.3", 10_402_003), AppVersion.compute(version(1, 4, 2), "acme", 3))
    }

    @Test
    fun `computes the upper limits of each component`() {
        assertEquals(19_999_999, AppVersion.compute(version(1, 99, 99), "acme", 999).code)
    }

    @Test
    fun `rejects minor above 99`() {
        assertThrows(DomainPropertiesException::class.java) { AppVersion.compute(version(1, 100, 0), "acme", 0) }
    }

    @Test
    fun `rejects patch above 99`() {
        assertThrows(DomainPropertiesException::class.java) { AppVersion.compute(version(1, 0, 100), "acme", 0) }
    }

    @Test
    fun `accepts the Google Play maximum and rejects anything above`() {
        assertEquals(2_100_000_000, AppVersion.compute(version(210, 0, 0), "acme", 0).code)
        assertThrows(DomainPropertiesException::class.java) { AppVersion.compute(version(210, 0, 0), "acme", 1) }
    }

    @Test
    fun `rejects versionCode zero`() {
        assertThrows(DomainPropertiesException::class.java) { AppVersion.compute(version(0, 0, 0), "acme", 0) }
    }

    @Test
    fun `rejects missing and unknown keys`() {
        val e = assertThrows(DomainPropertiesException::class.java) {
            AppVersion.compute("commonMajor=1\ncommonMinor=0\ncommonPath=1\n", "acme", 0)
        }

        assertEquals(2, e.errors.size)
    }
}
