package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        folder.root.resolve("settings.preferences_pb")
    }
    private var system: Currency? = Currency.getInstance("EUR")
    private val repository = DataStoreSettingsRepository(dataStore) { system }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun themeModeDefaultsToSystem() = runBlocking {
        assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
    }

    @Test
    fun themeModeIsStored() = runBlocking {
        repository.setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, repository.themeMode.first())
    }

    @Test
    fun unknownStoredThemeModeFallsBackToSystem() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("theme_mode")] = "SEPIA" }

        assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
    }

    @Test
    fun iconStyleIsMulticoloredByDefaultAndStored() = runBlocking {
        assertEquals(IconStyle.MULTICOLORED, repository.iconStyle.first())

        repository.setIconStyle(IconStyle.BLACK_AND_WHITE)

        assertEquals(IconStyle.BLACK_AND_WHITE, repository.iconStyle.first())
    }

    @Test
    fun unknownStoredIconStyleFallsBackToMulticolored() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("icon_style")] = "SEPIA" }

        assertEquals(IconStyle.MULTICOLORED, repository.iconStyle.first())
    }

    @Test
    fun regionFormatIsSystemDefaultUntilStoredAndCanBeReset() = runBlocking {
        assertNull(repository.regionFormat.first())

        repository.setRegionFormat("KE")
        assertEquals("KE", repository.regionFormat.first())

        repository.setRegionFormat(null)
        assertNull(repository.regionFormat.first())
    }

    @Test
    fun malformedStoredRegionFormatFallsBackToSystemDefault() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("region_format")] = "Kenya" }

        assertNull(repository.regionFormat.first())
    }

    @Test
    fun currencyDefaultsToTheSystemCurrency() = runBlocking {
        assertEquals(Currency.getInstance("EUR"), repository.currency.first())
    }

    @Test
    fun currencyIsUnsetWithoutSystemCurrency() = runBlocking {
        system = null

        assertNull(repository.currency.first())
    }

    @Test
    fun currencyIsStored() = runBlocking {
        repository.setCurrency(Currency.getInstance("JPY"))

        assertEquals(Currency.getInstance("JPY"), repository.currency.first())
    }

    @Test
    fun unknownStoredCurrencyFallsBackToTheDefault() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("currency")] = "EURO" }

        assertEquals(Currency.getInstance("EUR"), repository.currency.first())
    }

    @Test
    fun systemCurrencyIsTheFirstRegionWithACurrency() {
        // A language without region, then Switzerland.
        assertEquals(
            Currency.getInstance("CHF"),
            SystemCurrency.firstOf(listOf(Locale.forLanguageTag("en"), Locale.forLanguageTag("de-CH")))
        )
        // Antarctica has no currency.
        assertNull(SystemCurrency.firstOf(listOf(Locale.forLanguageTag("en-AQ"))))
    }

    @Test
    fun recentPhoneRegionsStartEmpty() = runBlocking {
        assertEquals(emptyList<String>(), repository.recentPhoneRegions.first())
    }

    @Test
    fun recentPhoneRegionsAreMostRecentFirstWithoutDuplicatesAndAtMostFive() = runBlocking {
        listOf("DE", "RU", "GB", "DE", "FR", "US", "VN").forEach { repository.addRecentPhoneRegion(it) }

        assertEquals(listOf("VN", "US", "FR", "DE", "GB"), repository.recentPhoneRegions.first())
    }

    @Test
    fun malformedStoredRegionsAreDropped() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("recent_phone_regions")] = "DE,+4930123,ru,,GB,DE" }

        assertEquals(listOf("DE", "GB"), repository.recentPhoneRegions.first())
    }

    @Test
    fun diacriticInsensitiveSearchIsOnByDefaultAndStored() = runBlocking {
        assertEquals(true, repository.diacriticInsensitiveSearch.first())

        repository.setDiacriticInsensitiveSearch(false)

        assertEquals(false, repository.diacriticInsensitiveSearch.first())
    }
}
