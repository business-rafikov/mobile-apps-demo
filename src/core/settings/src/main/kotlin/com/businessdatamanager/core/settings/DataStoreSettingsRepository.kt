package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import java.util.Currency
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val systemCurrency: SystemCurrency
) : SettingsRepository {

    // A settings file that cannot be read falls back to the documented defaults instead of crashing the app.
    private val preferences: Flow<Preferences> = dataStore.preferencesOrNull().map { it ?: emptyPreferences() }

    override val themeMode: Flow<ThemeMode> = preferences
        .map { prefs -> ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override val iconStyle: Flow<IconStyle> = preferences
        .map { prefs -> IconStyle.entries.firstOrNull { it.name == prefs[Keys.ICON_STYLE] } ?: IconStyle.MULTICOLORED }
        .distinctUntilChanged()

    override suspend fun setIconStyle(style: IconStyle) {
        dataStore.edit { it[Keys.ICON_STYLE] = style.name }
    }

    override val regionFormat: Flow<String?> =
        preferences.map { it[Keys.REGION_FORMAT]?.takeIf(REGION_CODE::matches) }.distinctUntilChanged()

    override suspend fun setRegionFormat(regionCode: String?) {
        require(regionCode == null || REGION_CODE.matches(regionCode)) { "Not an ISO 3166-1 alpha-2 code" }
        dataStore.edit {
            if (regionCode ==
                null
            ) {
                it.remove(Keys.REGION_FORMAT)
            } else {
                it[Keys.REGION_FORMAT] = regionCode
            }
        }
    }

    // An unknown stored code (e.g., from a restored backup) falls back to the default.
    override val currency: Flow<Currency?> = preferences
        .map { prefs ->
            prefs[Keys.CURRENCY]?.let { code -> runCatching { Currency.getInstance(code) }.getOrNull() }
                ?: systemCurrency.currency()
        }
        .distinctUntilChanged()

    override suspend fun setCurrency(currency: Currency) {
        dataStore.edit { it[Keys.CURRENCY] = currency.currencyCode }
    }

    override val isEncryptionAllowed: Flow<Boolean> =
        preferences.map { it[SettingsKeys.ALLOW_ENCRYPTION] ?: false }.distinctUntilChanged()

    override val encryptionConsentAt: Flow<Instant?> = preferences
        .map { prefs ->
            prefs[SettingsKeys.ENCRYPTION_CONSENT_AT]?.takeIf { prefs[SettingsKeys.ALLOW_ENCRYPTION] == true }
        }
        .map { millis -> millis?.let(Instant::ofEpochMilli) }
        .distinctUntilChanged()

    override suspend fun allowEncryption(confirmedAt: Instant) {
        dataStore.edit {
            it[SettingsKeys.ALLOW_ENCRYPTION] = true
            it[SettingsKeys.ENCRYPTION_CONSENT_AT] = confirmedAt.toEpochMilli()
        }
    }

    override val encryptStoredData: Flow<Boolean> = preferences
        .map { it[SettingsKeys.ALLOW_ENCRYPTION] == true && it[SettingsKeys.ENCRYPT_STORED_DATA] == true }
        .distinctUntilChanged()

    override suspend fun setEncryptStoredData(enabled: Boolean) {
        check(!enabled || isEncryptionAllowed.first()) { "Encryption is not allowed" }
        dataStore.edit { it[SettingsKeys.ENCRYPT_STORED_DATA] = enabled }
    }

    override val diacriticInsensitiveSearch: Flow<Boolean> =
        preferences.map { it[Keys.DIACRITIC_INSENSITIVE_SEARCH] ?: true }.distinctUntilChanged()

    override suspend fun setDiacriticInsensitiveSearch(enabled: Boolean) {
        dataStore.edit { it[Keys.DIACRITIC_INSENSITIVE_SEARCH] = enabled }
    }

    // Unknown or malformed entries (e.g., from a restored backup) are dropped instead of failing.
    override val recentPhoneRegions: Flow<List<String>> = preferences
        .map { prefs -> parseRegions(prefs[Keys.RECENT_PHONE_REGIONS]) }
        .distinctUntilChanged()

    override suspend fun addRecentPhoneRegion(regionCode: String) {
        require(REGION_CODE.matches(regionCode)) { "Not an ISO 3166-1 alpha-2 code" }
        dataStore.edit { prefs ->
            val others = parseRegions(prefs[Keys.RECENT_PHONE_REGIONS]).filterNot { it == regionCode }
            val recent = listOf(regionCode) + others
            prefs[Keys.RECENT_PHONE_REGIONS] = recent.take(SettingsRepository.MAX_RECENT_PHONE_REGIONS)
                .joinToString(REGION_SEPARATOR)
        }
    }

    private fun parseRegions(stored: String?): List<String> = stored.orEmpty()
        .split(REGION_SEPARATOR)
        .filter(REGION_CODE::matches)
        .distinct()
        .take(SettingsRepository.MAX_RECENT_PHONE_REGIONS)

    private companion object {
        val REGION_CODE = Regex("[A-Z]{2}")
        const val REGION_SEPARATOR = ","
    }

    /** Stored key names and values are persisted: never rename them. */
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")

        val ICON_STYLE = stringPreferencesKey("icon_style")

        /** ISO 3166-1 alpha-2 code; absent = System default. */
        val REGION_FORMAT = stringPreferencesKey("region_format")

        /** ISO 4217 code. */
        val CURRENCY = stringPreferencesKey("currency")

        val DIACRITIC_INSENSITIVE_SEARCH = booleanPreferencesKey("diacritic_insensitive_search")

        /** Comma-separated region codes, most recent first; never phone numbers. */
        val RECENT_PHONE_REGIONS = stringPreferencesKey("recent_phone_regions")
    }
}

/** Keys that more than one repository of this module reads; persisted: never rename them. */
internal object SettingsKeys {
    val ALLOW_ENCRYPTION = booleanPreferencesKey("allow_encryption")

    /** Epoch milliseconds of the confirmed "Allow encryption" dialog; stored only on the device. */
    val ENCRYPTION_CONSENT_AT = longPreferencesKey("encryption_consent_at")
    val ENCRYPT_STORED_DATA = booleanPreferencesKey("encrypt_stored_data")
    val ENCRYPT_BACKUPS = booleanPreferencesKey("encrypt_backups")
    val ENCRYPT_FILES = booleanPreferencesKey("encrypt_exported_files")
    val REMEMBER_PASSWORD = booleanPreferencesKey("remember_export_password")
    val APP_LOCK = booleanPreferencesKey("app_lock")

    /** The settings were damaged and replaced, and the user has not confirmed the message about it. */
    val WAS_RESET = booleanPreferencesKey("settings_were_reset")

    /** Everything that turning "Allow encryption" off resets. */
    val ENCRYPTION = listOf(
        ALLOW_ENCRYPTION,
        ENCRYPTION_CONSENT_AT,
        ENCRYPT_STORED_DATA,
        ENCRYPT_BACKUPS,
        ENCRYPT_FILES,
        REMEMBER_PASSWORD
    )
}
