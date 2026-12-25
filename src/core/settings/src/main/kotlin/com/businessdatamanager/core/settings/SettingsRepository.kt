package com.businessdatamanager.core.settings

import java.time.Instant
import java.util.Currency
import kotlinx.coroutines.flow.Flow

/**
 * App settings with their defaults from claude/features/settings.md. Settings are added here as the features that use
 * them are implemented. The app language is not stored here: it is the per-app locale (claude/main/localization.md §3).
 */
interface SettingsRepository {
    val themeMode: Flow<ThemeMode>

    suspend fun setThemeMode(mode: ThemeMode)

    /** Settings → General → Icon style (claude/main/ui.md, *Icons*). */
    val iconStyle: Flow<IconStyle>

    suspend fun setIconStyle(style: IconStyle)

    /**
     * Settings → General → Region format (claude/main/localization.md §3): the region (ISO 3166-1 alpha-2) of the
     * formatting locale; `null` = System default.
     */
    val regionFormat: Flow<String?>

    suspend fun setRegionFormat(regionCode: String?)

    /**
     * Settings → General → Currency, used by every money value (claude/features/settings.md, *Currency*;
     * claude/data/common-db.md):
     * the user's choice, otherwise the currency of the system region; `null` when neither exists.
     */
    val currency: Flow<Currency?>

    suspend fun setCurrency(currency: Currency)

    /**
     * Settings → Security → "Allow encryption" (claude/features/storage-encryption.md, *Allow encryption*). No key is
     * created and nothing is encrypted while it is off.
     */
    val isEncryptionAllowed: Flow<Boolean>

    /** When the user confirmed the "Allow encryption" dialog; `null` while encryption is not allowed. */
    val encryptionConsentAt: Flow<Instant?>

    /** Turns on "Allow encryption", only after the user ticked and confirmed its dialog at [confirmedAt]. */
    suspend fun allowEncryption(confirmedAt: Instant)

    /** Settings → Security → "Encrypt stored data" (claude/features/storage-encryption.md). */
    val encryptStoredData: Flow<Boolean>

    /** @throws IllegalStateException when turning it on while encryption is not allowed */
    suspend fun setEncryptStoredData(enabled: Boolean)

    /**
     * Settings → Data → "Diacritic-insensitive search" (claude/features/settings.md; claude/main/localization.md §5):
     * letters match without their accents in every search and selection list.
     */
    val diacriticInsensitiveSearch: Flow<Boolean>

    suspend fun setDiacriticInsensitiveSearch(enabled: Boolean)

    /**
     * The recent block of the phone input control's country list: region codes (ISO 3166-1 alpha-2), most recent
     * first, at most [MAX_RECENT_PHONE_REGIONS], never a phone number (claude/main/field-types.md, *Phone input
     * control*). Not a visible setting.
     */
    val recentPhoneRegions: Flow<List<String>>

    /** Moves [regionCode] to the front of [recentPhoneRegions] when a phone number of that region is saved. */
    suspend fun addRecentPhoneRegion(regionCode: String)

    companion object {
        const val MAX_RECENT_PHONE_REGIONS = 5
    }
}
