package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class DataStoreExportSettings @Inject constructor(private val dataStore: DataStore<Preferences>) :
    ExportSettingsRepository {

    override val exportSettings: Flow<ExportSettings> = dataStore.preferencesOrNull()
        .map { it?.let(::read) ?: ExportSettings(isReadable = false) }
        .distinctUntilChanged()

    override suspend fun update(transform: (ExportSettings) -> ExportSettings) {
        dataStore.edit { prefs ->
            val changed = transform(read(prefs))
            val needsEncryption = changed.encryptFiles || changed.rememberPassword
            check(!needsEncryption || prefs[SettingsKeys.ALLOW_ENCRYPTION] == true) { "Encryption is not allowed" }
            write(prefs, changed)
        }
    }

    // Unknown stored values (e.g., from a restored backup) fall back to the default.
    private fun read(prefs: Preferences) = ExportSettings(
        format = DefaultExportFormat.entries.firstOrNull { it.name == prefs[Keys.FORMAT] } ?: DefaultExportFormat.XLSX,
        delimiter = prefs[Keys.DELIMITER]?.singleOrNull()?.takeIf { it in ExportSettings.DELIMITERS },
        includePhotos = prefs[Keys.PHOTOS] ?: false,
        includeAudio = prefs[Keys.AUDIO] ?: false,
        language = prefs[Keys.LANGUAGE],
        region = when (val stored = prefs[Keys.REGION]) {
            null -> ExportFormatRegion.SameAsApp
            MACHINE -> ExportFormatRegion.Machine
            else -> if (REGION.matches(stored)) ExportFormatRegion.Region(stored) else ExportFormatRegion.SameAsApp
        },
        includeValueKeys = prefs[Keys.VALUE_KEYS] ?: false,
        emailRecipient = prefs[Keys.RECIPIENT],
        subjectTemplate = prefs[Keys.SUBJECT],
        showPrivacyNotice = prefs[Keys.NOTICE] ?: true,
        encryptFiles = prefs[SettingsKeys.ALLOW_ENCRYPTION] == true && prefs[Keys.ENCRYPT] == true,
        rememberPassword = prefs[SettingsKeys.ALLOW_ENCRYPTION] == true && prefs[Keys.REMEMBER] == true
    )

    private fun write(prefs: MutablePreferences, settings: ExportSettings) {
        prefs[Keys.FORMAT] = settings.format.name
        prefs.put(Keys.DELIMITER, settings.delimiter?.toString())
        prefs[Keys.PHOTOS] = settings.includePhotos
        prefs[Keys.AUDIO] = settings.includeAudio
        prefs.put(Keys.LANGUAGE, settings.language)
        prefs.put(
            Keys.REGION,
            when (val region = settings.region) {
                ExportFormatRegion.SameAsApp -> null
                ExportFormatRegion.Machine -> MACHINE
                is ExportFormatRegion.Region -> region.code
            }
        )
        prefs[Keys.VALUE_KEYS] = settings.includeValueKeys
        prefs.put(Keys.RECIPIENT, settings.emailRecipient?.trim()?.ifEmpty { null })
        prefs.put(Keys.SUBJECT, settings.subjectTemplate?.trim()?.ifEmpty { null })
        prefs[Keys.NOTICE] = settings.showPrivacyNotice
        prefs[Keys.ENCRYPT] = settings.encryptFiles
        prefs[Keys.REMEMBER] = settings.rememberPassword
    }

    private fun MutablePreferences.put(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private companion object {
        val REGION = Regex("[A-Z]{2}")
        const val MACHINE = "machine"
    }

    /** Stored key names and values are persisted: never rename them. */
    private object Keys {
        val FORMAT = stringPreferencesKey("export_format")
        val DELIMITER = stringPreferencesKey("export_csv_delimiter")
        val PHOTOS = booleanPreferencesKey("export_include_photos")
        val AUDIO = booleanPreferencesKey("export_include_audio")
        val LANGUAGE = stringPreferencesKey("export_language")
        val REGION = stringPreferencesKey("export_format_region")
        val VALUE_KEYS = booleanPreferencesKey("export_include_value_keys")
        val RECIPIENT = stringPreferencesKey("export_email_recipient")
        val SUBJECT = stringPreferencesKey("export_subject_template")
        val NOTICE = booleanPreferencesKey("export_show_privacy_notice")
        val ENCRYPT = SettingsKeys.ENCRYPT_FILES
        val REMEMBER = SettingsKeys.REMEMBER_PASSWORD
    }
}
