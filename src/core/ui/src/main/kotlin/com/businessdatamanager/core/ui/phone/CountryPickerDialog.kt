package com.businessdatamanager.core.ui.phone

import android.content.res.Resources
import android.icu.text.Collator
import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.PhoneRegion
import com.businessdatamanager.core.ui.component.SearchableListDialog
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.search.TextSearch
import java.util.Locale

/**
 * The country list of the phone input control (`claude/main/field-types.md`, *Phone input control*): every supported
 * country with its localized name and calling code, searchable by both, with the recent block above the full list.
 */
@Composable
internal fun CountryPickerDialog(
    regions: List<PhoneRegion>,
    recentRegions: List<String>,
    selected: String,
    foldDiacritics: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val locale = formattingLocale()
    val resources = LocalResources.current
    val entries = remember(regions, locale, foldDiacritics) {
        countryEntries(regions, locale, TextSearch(locale, foldDiacritics), resources)
    }
    val recent = remember(entries, recentRegions) {
        recentRegions.mapNotNull { code -> entries.firstOrNull { it.key == code } }
    }
    SearchableListDialog(
        title = stringResource(R.string.form_phone_country_title),
        entries = entries,
        selectedKey = selected,
        onSelect = onSelect,
        onDismiss = onDismiss,
        recent = recent,
        recentHeading = stringResource(R.string.form_phone_country_recent),
        allHeading = stringResource(R.string.form_phone_country_all)
    )
}

private fun countryEntries(
    regions: List<PhoneRegion>,
    locale: Locale,
    search: TextSearch,
    resources: Resources
): List<SelectionEntry> {
    val collator = Collator.getInstance(locale)
    return regions
        .map { region -> region to countryName(region.code, locale) }
        .sortedWith { first, second -> collator.compare(first.second, second.second) }
        .map { (region, name) ->
            SelectionEntry(region.code, countryLabel(resources, region, locale)) { query ->
                // By name, or by calling code with or without "+".
                val code = query.trim().removePrefix("+")
                search.matches(name, query) ||
                    (code.isNotEmpty() && code.all(Char::isDigit) && region.callingCode.toString().startsWith(code))
            }
        }
}

internal fun countryName(code: String, locale: Locale): String =
    Locale.Builder().setRegion(code).build().getDisplayCountry(locale).ifEmpty { code }

/** "Russia +7"; the calling code is isolated so it stays `+7` in RTL text (claude/main/localization.md §5). */
internal fun countryLabel(resources: Resources, region: PhoneRegion, locale: Locale): String = resources.getString(
    R.string.form_phone_country_value,
    countryName(region.code, locale),
    BidiFormatter.getInstance(locale).unicodeWrap("+${region.callingCode}", TextDirectionHeuristics.LTR)
)
