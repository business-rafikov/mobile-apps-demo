package com.businessdatamanager.core.ui.locale

import android.content.res.Resources
import android.icu.text.Collator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.SearchableListDialog
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.phone.countryName
import com.businessdatamanager.core.ui.search.TextSearch
import java.util.Currency
import java.util.Date
import java.util.Locale

/**
 * Every ISO 3166-1 country and region by its localized name, searchable by name and code.
 *
 * @param special entries above the countries, as key to label, e.g. "System default"
 */
@Composable
fun RegionPickerDialog(
    title: String,
    selected: String?,
    foldDiacritics: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    special: List<Pair<String, String>> = emptyList()
) {
    val locale = formattingLocale()
    val entries = remember(locale, foldDiacritics, special) {
        val search = TextSearch(locale, foldDiacritics)
        special.map { (key, label) -> SelectionEntry(key, label) { search.matches(label, it) } } +
            regionEntries(locale, search)
    }
    SearchableListDialog(title, entries, selected, onSelect, onDismiss)
}

/** Every current ISO 4217 currency by its localized name, searchable by name and code. */
@Composable
fun CurrencyPickerDialog(
    selected: String?,
    foldDiacritics: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val locale = formattingLocale()
    val resources = LocalResources.current
    val entries = remember(locale, resources, foldDiacritics) {
        currencyEntries(resources, locale, TextSearch(locale, foldDiacritics))
    }
    SearchableListDialog(stringResource(R.string.form_currency_title), entries, selected, onSelect, onDismiss)
}

/** The localized name of [region], as the list shows it. */
fun regionLabel(region: String, locale: Locale): String = countryName(region, locale)

/** "Euro (EUR)". */
fun currencyLabel(resources: Resources, currency: Currency, locale: Locale): String =
    resources.getString(R.string.form_currency_value, currency.getDisplayName(locale), currency.currencyCode)

internal fun regionEntries(locale: Locale, search: TextSearch): List<SelectionEntry> {
    val collator = Collator.getInstance(locale)
    return Locale.getISOCountries()
        .map { it to countryName(it, locale) }
        .sortedWith { first, second -> collator.compare(first.second, second.second) }
        .map { (code, name) ->
            SelectionEntry(code, name) { query ->
                search.matches(name, query) || code.equals(query.trim(), ignoreCase = true)
            }
        }
}

internal fun currencyEntries(resources: Resources, locale: Locale, search: TextSearch): List<SelectionEntry> {
    val collator = Collator.getInstance(locale)
    return currentCurrencies()
        .map { it to it.getDisplayName(locale) }
        .sortedWith { first, second -> collator.compare(first.second, second.second) }
        .map { (currency, name) ->
            SelectionEntry(currency.currencyCode, currencyLabel(resources, currency, locale)) { query ->
                search.matches(name, query) || currency.currencyCode.startsWith(query.trim(), ignoreCase = true)
            }
        }
}

/** The currencies in use today: without withdrawn ones, and without metals and test codes, which have no digits. */
internal fun currentCurrencies(today: Date = Date()): List<Currency> = Currency.getAvailableCurrencies().filter {
    it.defaultFractionDigits >= 0 && android.icu.util.Currency.isAvailable(it.currencyCode, today, today)
}
