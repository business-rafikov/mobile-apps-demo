package com.businessdatamanager.core.settings

import com.businessdatamanager.core.settings.ExportFormatRegion.SameAsApp
import kotlinx.coroutines.flow.Flow

/** Settings → Export → Default format; the names are those of `ExportFormat` in `:core:model`. */
enum class DefaultExportFormat { XLSX, CSV, TXT }

/** Settings → Export → Export format region (claude/main/localization.md §7). */
sealed interface ExportFormatRegion {
    data object SameAsApp : ExportFormatRegion

    /** Machine (ISO). */
    data object Machine : ExportFormatRegion

    /** @property code ISO 3166-1 alpha-2 */
    data class Region(val code: String) : ExportFormatRegion
}

/**
 * The Export section of claude/features/settings.md with its defaults, and the export switches of its Security section.
 *
 * @property delimiter the CSV delimiter; `null` = locale-based
 * @property language BCP-47 tag of the export language; `null` = same as app
 * @property subjectTemplate the email subject; `null` = the localized default
 * @property encryptFiles "Encrypt exported and shared files"; always off while encryption is not allowed
 * @property rememberPassword "Remember export password"; always off while encryption is not allowed
 * @property isReadable `false` = the stored settings cannot be read now, so nobody knows whether a file must be
 *   protected: nothing is exported
 */
data class ExportSettings(
    val format: DefaultExportFormat = DefaultExportFormat.XLSX,
    val delimiter: Char? = null,
    val includePhotos: Boolean = false,
    val includeAudio: Boolean = false,
    val language: String? = null,
    val region: ExportFormatRegion = SameAsApp,
    val includeValueKeys: Boolean = false,
    val emailRecipient: String? = null,
    val subjectTemplate: String? = null,
    val showPrivacyNotice: Boolean = true,
    val encryptFiles: Boolean = false,
    val rememberPassword: Boolean = false,
    val isReadable: Boolean = true
) {
    init {
        require(delimiter == null || delimiter in DELIMITERS) { "Not a CSV delimiter" }
    }

    companion object {
        /** The CSV delimiters of claude/features/export.md, *Spreadsheet*. */
        val DELIMITERS = listOf(',', ';', '\t')
    }
}

interface ExportSettingsRepository {
    val exportSettings: Flow<ExportSettings>

    /** @throws IllegalStateException when turning on encryption or the remembered password while it is not allowed */
    suspend fun update(transform: (ExportSettings) -> ExportSettings)
}
