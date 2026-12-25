package com.businessdatamanager.core.ui.phone

import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Cases (a) and (b) of claude/main/field-types.md, *Phone input control*. */
@RunWith(RobolectricTestRunner::class)
class PhoneInputTest {
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())

    @Test
    fun emptyInput() {
        assertEquals(PhoneResolution.Empty, phones.resolve(PhoneInputValue("  "), "DE"))
    }

    @Test
    fun caseAInternational() {
        assertEquals(
            PhoneResolution.Valid("+79063293556", "RU"),
            phones.resolve(PhoneInputValue("+7 (906) 329-35-56"), "GB")
        )
    }

    @Test
    fun caseANationalInTheDefaultRegion() {
        assertEquals(
            PhoneResolution.Valid("+441234567890", "GB"),
            phones.resolve(PhoneInputValue("01234 567890"), "GB")
        )
    }

    @Test
    fun caseAInvalid() {
        assertEquals(PhoneResolution.Invalid, phones.resolve(PhoneInputValue("12"), "DE"))
    }

    @Test
    fun caseBChosenCountryWithEditedDigits() {
        val input = PhoneInputValue("(906) 329-35-56", chosenRegion = "RU")

        assertEquals(PhoneResolution.Valid("+79063293556", "RU"), phones.resolve(input, "DE"))
    }

    @Test
    fun caseBStaysInvalidUntilTheNationalPrefixIsRemoved() {
        val input = PhoneInputValue("8 (906) 329-35-56", chosenRegion = "RU")

        assertEquals(PhoneResolution.Invalid, phones.resolve(input, "DE"))
    }

    @Test
    fun aPlusOverridesTheChosenCountry() {
        val input = PhoneInputValue("+44 1234 567890", chosenRegion = "RU")

        assertEquals(PhoneResolution.Valid("+441234567890", "GB"), phones.resolve(input, "DE"))
    }

    @Test
    fun inputAcceptsBusinessCardCharactersOnly() {
        assertEquals("+7 (906) 329-35-56", "+7 (906) 329-35-56 ext.".filter(PhoneInputValue::accepts).trim())
    }

    @Test
    fun defaultRegion() {
        assertEquals("AT", phoneDefaultRegion("AT", Locale.GERMANY))
        assertEquals("DE", phoneDefaultRegion(null, Locale.GERMANY))
        assertEquals("ZZ", phoneDefaultRegion(null, Locale.GERMAN))
    }
}
