package com.businessdatamanager.core.ui.search

import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The phone rules of `claude/features/capture.md`, *Selecting related records*; the numbers are invented. */
@RunWith(RobolectricTestRunner::class)
class ContactSearchTest {
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())

    private fun search(region: String) =
        ContactSearch(TextSearch(Locale.ENGLISH, foldDiacritics = true), phones, region)

    @Test
    fun namesMatchAnywhere() {
        assertTrue(search("RU").matches("Anna Petrova", null, "petr"))
        assertFalse(search("RU").matches("Anna Petrova", null, "ivan"))
    }

    @Test
    fun typedDigitsMatchTheStoredNumber() {
        assertTrue(search("RU").matches("A", "+79063293556", "329 35"))
    }

    @Test
    fun aFullNationalNumberIsNormalized() {
        assertTrue(search("RU").matches("A", "+79063293556", "8 906 329-35-56"))
    }

    @Test
    fun aPartialNumberMatchesWithTheCallingCodeInsteadOfTheNationalPrefix() {
        assertTrue(search("RU").matches("A", "+79063293556", "8906"))
        assertTrue(search("GB").matches("A", "+447700900123", "07700"))
        assertFalse(search("GB").matches("A", "+79063293556", "8906"))
    }

    @Test
    fun textThatIsNotAPhoneNumberNeverMatchesTheNumber() {
        assertFalse(search("RU").matches("A", "+79063293556", "906 x"))
    }
}
