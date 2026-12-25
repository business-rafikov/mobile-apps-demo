package com.businessdatamanager.feature.settings

import android.content.Context
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.DefaultExportFormat
import com.businessdatamanager.core.settings.ExportFormatRegion
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.IconStyle
import com.businessdatamanager.core.settings.ThemeMode
import com.businessdatamanager.core.ui.language.AppLanguages
import com.businessdatamanager.core.ui.locale.currencyLabel
import com.businessdatamanager.core.ui.locale.regionLabel
import com.businessdatamanager.feature.settings.about.AboutEntries
import com.businessdatamanager.feature.settings.about.AboutFacts
import java.util.Currency
import java.util.Locale

/**
 * The entries of the Settings page in their order (`claude/features/settings.md`).
 *
 * @param context has the app language
 * @param locale the formatting locale
 * @param appLanguage the chosen app language; `null` = System default
 * @param defaultSubject the email subject used until the user enters one
 * @param about what the About section shows
 */
internal class SettingGroups(
    private val context: Context,
    private val locale: Locale,
    private val appLanguage: String?,
    private val defaultSubject: String,
    private val about: AboutFacts,
    private val actions: SettingsActions
) {
    fun of(state: SettingsState): List<SettingGroup> = listOfNotNull(
        SettingGroup(text(R.string.settings_section_general), general(state.general)),
        SecurityEntries(context, locale, state, actions).group(),
        SettingGroup(text(R.string.common_action_export), files(state.export) + email(state.export)),
        DataEntries(context, locale, state, actions).group(),
        DomainEntries(context, state.domain, state.domainValues, actions.domain).group(),
        AboutEntries(context, about, actions.about).group()
    )

    private fun general(state: GeneralSettings): List<SettingEntry> {
        val systemDefault = text(R.string.settings_system_default)
        return listOf(
            language(R.string.settings_language, appLanguage, systemDefault, actions.setLanguage),
            SettingEntry.Value(
                text(R.string.settings_region),
                state.region?.let { regionLabel(it, locale) } ?: systemDefault,
                SettingEditor.Region(state.region ?: DEFAULT, listOf(DEFAULT to systemDefault)) { key ->
                    actions.setRegion(key.takeIf { it != DEFAULT })
                }
            ),
            options(R.string.settings_theme, ThemeMode.entries, state.theme, { text(it.label) }, actions.setTheme),
            SettingEntry.Value(
                text(R.string.form_currency_title),
                state.currency?.let { currencyLabel(context.resources, it, locale) }
                    ?: text(R.string.form_value_not_set),
                SettingEditor.CurrencyChoice(state.currency?.currencyCode) {
                    actions.setCurrency(Currency.getInstance(it))
                }
            ),
            options(
                R.string.settings_icon_style,
                IconStyle.entries,
                state.iconStyle,
                { text(it.label) },
                actions.setIconStyle
            )
        )
    }

    private fun files(state: ExportSettings): List<SettingEntry> {
        val sameAsApp = text(R.string.settings_same_as_app)
        return listOf(
            options(R.string.settings_export_format, DefaultExportFormat.entries, state.format, { text(it.label) }) {
                update { copy(format = it) }
            },
            options(
                R.string.settings_export_delimiter,
                listOf(null) + ExportSettings.DELIMITERS,
                state.delimiter,
                { text(delimiterLabel(it)) }
            ) { update { copy(delimiter = it) } },
            toggle(R.string.export_include_photos, state.includePhotos) { copy(includePhotos = it) },
            toggle(R.string.export_include_audio, state.includeAudio) { copy(includeAudio = it) },
            language(R.string.settings_export_language, state.language, sameAsApp) { update { copy(language = it) } },
            exportRegion(state.region, sameAsApp),
            toggle(R.string.settings_export_value_keys, state.includeValueKeys) { copy(includeValueKeys = it) }
        )
    }

    private fun email(state: ExportSettings) = listOf(
        SettingEntry.Value(
            text(R.string.settings_export_recipient),
            state.emailRecipient ?: text(R.string.form_value_not_set),
            SettingEditor.TextInput(state.emailRecipient.orEmpty(), isEmail = true) {
                update { copy(emailRecipient = it) }
            }
        ),
        SettingEntry.Value(
            text(R.string.settings_export_subject),
            state.subjectTemplate ?: defaultSubject,
            SettingEditor.TextInput(state.subjectTemplate.orEmpty(), isEmail = false) {
                update { copy(subjectTemplate = it) }
            }
        ),
        toggle(R.string.settings_export_notice, state.showPrivacyNotice) { copy(showPrivacyNotice = it) }
    )

    private fun exportRegion(region: ExportFormatRegion, sameAsApp: String): SettingEntry {
        val machine = text(R.string.settings_export_machine)
        val (key, value) = when (region) {
            ExportFormatRegion.SameAsApp -> DEFAULT to sameAsApp
            ExportFormatRegion.Machine -> MACHINE to machine
            is ExportFormatRegion.Region -> region.code to regionLabel(region.code, locale)
        }
        return SettingEntry.Value(
            text(R.string.settings_export_region),
            value,
            SettingEditor.Region(key, listOf(DEFAULT to sameAsApp, MACHINE to machine)) { chosen ->
                val chosenRegion = when (chosen) {
                    DEFAULT -> ExportFormatRegion.SameAsApp
                    MACHINE -> ExportFormatRegion.Machine
                    else -> ExportFormatRegion.Region(chosen)
                }
                update { copy(region = chosenRegion) }
            }
        )
    }

    private fun language(name: Int, selected: String?, defaultLabel: String, onSelect: (String?) -> Unit) =
        SettingEntry.Value(
            text(name),
            selected?.let { AppLanguages.displayName(context, it) } ?: defaultLabel,
            SettingEditor.Language(selected, defaultLabel, onSelect)
        )

    private fun <T> options(name: Int, values: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
        SettingEntry.Value(
            text(name),
            label(selected),
            SettingEditor.Options(values.map { Option(label(it), it == selected) { onSelect(it) } })
        )

    private fun toggle(name: Int, checked: Boolean, change: ExportSettings.(Boolean) -> ExportSettings) =
        SettingEntry.Toggle(text(name), checked) { value -> update { change(value) } }

    private fun update(change: ExportSettings.() -> ExportSettings) = actions.updateExport { it.change() }

    private fun text(id: Int) = context.getString(id)

    private companion object {
        /** Keys of the entries above the countries; never a region code. */
        const val DEFAULT = ""
        const val MACHINE = "machine"
    }
}

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_system_default
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

private val IconStyle.label: Int
    get() = when (this) {
        IconStyle.MULTICOLORED -> R.string.settings_icon_multicolored
        IconStyle.BLACK_AND_WHITE -> R.string.settings_icon_black_white
    }

private val DefaultExportFormat.label: Int
    get() = when (this) {
        DefaultExportFormat.XLSX -> R.string.export_format_xlsx
        DefaultExportFormat.CSV -> R.string.export_format_csv
        DefaultExportFormat.TXT -> R.string.export_format_txt
    }

private fun delimiterLabel(delimiter: Char?): Int = when (delimiter) {
    ',' -> R.string.settings_delimiter_comma
    ';' -> R.string.settings_delimiter_semicolon
    '\t' -> R.string.settings_delimiter_tab
    else -> R.string.settings_delimiter_region
}
