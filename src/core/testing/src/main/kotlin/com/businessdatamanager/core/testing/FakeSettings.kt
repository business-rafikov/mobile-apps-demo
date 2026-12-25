package com.businessdatamanager.core.testing

import com.businessdatamanager.core.settings.IconStyle
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.settings.ThemeMode
import java.time.Instant
import java.util.Currency
import kotlinx.coroutines.flow.MutableStateFlow

/** The settings in memory, starting with the defaults of a new installation and the currency Euro. */
class FakeSettings : SettingsRepository {
    override val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    override val iconStyle = MutableStateFlow(IconStyle.MULTICOLORED)
    override val regionFormat = MutableStateFlow<String?>(null)
    override val currency = MutableStateFlow<Currency?>(Currency.getInstance("EUR"))
    override val isEncryptionAllowed = MutableStateFlow(false)
    override val encryptionConsentAt = MutableStateFlow<Instant?>(null)
    override val encryptStoredData = MutableStateFlow(false)
    override val diacriticInsensitiveSearch = MutableStateFlow(true)
    override val recentPhoneRegions = MutableStateFlow<List<String>>(emptyList())

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeMode.value = mode
    }

    override suspend fun setIconStyle(style: IconStyle) {
        iconStyle.value = style
    }

    override suspend fun setRegionFormat(regionCode: String?) {
        regionFormat.value = regionCode
    }

    override suspend fun setCurrency(currency: Currency) {
        this.currency.value = currency
    }

    override suspend fun allowEncryption(confirmedAt: Instant) {
        isEncryptionAllowed.value = true
        encryptionConsentAt.value = confirmedAt
    }

    override suspend fun setEncryptStoredData(enabled: Boolean) {
        check(!enabled || isEncryptionAllowed.value) { "Encryption is not allowed" }
        encryptStoredData.value = enabled
    }

    override suspend fun setDiacriticInsensitiveSearch(enabled: Boolean) {
        diacriticInsensitiveSearch.value = enabled
    }

    override suspend fun addRecentPhoneRegion(regionCode: String) {
        recentPhoneRegions.value =
            (listOf(regionCode) + recentPhoneRegions.value.filterNot { it == regionCode }).take(RECENT_REGIONS)
    }

    private companion object {
        const val RECENT_REGIONS = 5
    }
}
