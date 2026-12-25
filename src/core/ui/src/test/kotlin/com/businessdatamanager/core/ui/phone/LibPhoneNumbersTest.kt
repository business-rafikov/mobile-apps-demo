package com.businessdatamanager.core.ui.phone

import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.model.field.PhoneRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The examples of claude/main/field-types.md, *Phone input control*, with the real libphonenumber metadata. */
@RunWith(RobolectricTestRunner::class)
class LibPhoneNumbersTest {
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())

    @Test
    fun internationalInputIsNormalized() {
        assertEquals("+79063293556", phones.toE164("+7 (906) 329-35-56", "DE"))
    }

    @Test
    fun nationalInputUsesTheDefaultRegion() {
        assertEquals("+441234567890", phones.toE164("01234 567890", "GB"))
    }

    @Test
    fun invalidNumbersAreRejected() {
        assertNull(phones.toE164("12345", "DE"))
        assertNull(phones.toE164("not a number", "DE"))
    }

    @Test
    fun displaysInInternationalFormat() {
        assertEquals("+49 30 123456", phones.formatInternational("+4930123456"))
    }

    @Test
    fun knowsTheRegionOfANumber() {
        assertEquals("RU", phones.regionOf("+79063293556"))
        assertEquals("GB", phones.regionOf("+441234567890"))
    }

    @Test
    fun callingCodeWithNationalDigits() {
        assertEquals("+79063293556", phones.withCallingCode("RU", "(906) 329-35-56"))
    }

    @Test
    fun callingCodeKeepsANationalPrefixTheUserLeftIn() {
        assertNull(phones.withCallingCode("RU", "8 (906) 329-35-56"))
    }

    @Test
    fun callingCodeWithNativeDigits() {
        val arabicIndic = "\u0669\u0660\u0666 \u0663\u0662\u0669 \u0663\u0665 \u0665\u0666"

        assertEquals("+79063293556", phones.withCallingCode("RU", arabicIndic))
    }

    @Test
    fun listsEverySupportedRegion() {
        val regions = phones.supportedRegions()

        assertTrue(PhoneRegion("RU", 7) in regions)
        assertTrue(PhoneRegion("DE", 49) in regions)
        assertTrue(regions.size > 200)
    }
}
