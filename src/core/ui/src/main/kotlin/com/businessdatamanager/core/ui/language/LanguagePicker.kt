package com.businessdatamanager.core.ui.language

import android.icu.text.Collator
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.search.TextSearch
import java.util.Locale

/**
 * The language list of onboarding and Settings (claude/main/localization.md §3, *Language list*): a search field above
 * the groups, which are collapsed when the list opens and expanded by a tap; the group holding [selected] names it
 * while collapsed. A search shows the matching languages in their groups, expanded.
 */
@Composable
fun LanguagePicker(
    languages: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    country: String? = rememberCurrentCountry()
) {
    val locale = LocalConfiguration.current.locales[0]
    val catalog = rememberCatalog()
    val groups = rememberSections(languages, catalog, locale)
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = remember(locale) { TextSearch(locale, foldDiacritics = true) }
    val shown = if (query.isBlank()) {
        groups
    } else {
        groups.map { section -> section.copy(languages = section.languages.filter { it.matches(search, query) }) }
            .filter { it.languages.isNotEmpty() }
    }
    Column(modifier = modifier.selectableGroup()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.common_search_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
        if (query.isBlank()) {
            CountrySection(country, catalog.countrySection(country, languages), groups, selected, onSelect)
        }
        if (shown.isEmpty()) {
            Text(stringResource(R.string.common_search_nothing_found), modifier = Modifier.padding(vertical = 16.dp))
        }
        shown.forEach { section ->
            val open = query.isNotBlank() || section.group.name in expanded
            GroupSection(section, open, enabled = query.isBlank(), selected, onSelect) {
                expanded = if (open) expanded - section.group.name else expanded + section.group.name
            }
        }
    }
}

/**
 * English and the shipped languages of the user's country, in their own names, above the groups; under a heading
 * without a country name when the country is unknown.
 */
@Composable
private fun CountrySection(
    country: String?,
    local: List<String>,
    groups: List<LanguageSection>,
    selected: String,
    onSelect: (String) -> Unit
) {
    if (local.isEmpty()) return
    val locale = LocalConfiguration.current.locales[0]
    val entries = groups.flatMap { it.languages }.associateBy { it.tag }
    Text(
        if (country == null) {
            stringResource(R.string.languages_country_section_unknown)
        } else {
            val countryName = Locale.Builder().setRegion(country).build().getDisplayCountry(locale)
            stringResource(R.string.languages_country_section, countryName)
        },
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(vertical = 8.dp)
    )
    local.forEach { tag -> entries[tag]?.let { LanguageRow(it, selected, onSelect) } }
    HorizontalDivider()
}

@Composable
private fun GroupSection(
    section: LanguageSection,
    open: Boolean,
    enabled: Boolean,
    selected: String,
    onSelect: (String) -> Unit,
    onToggle: () -> Unit
) {
    val current = section.languages.firstOrNull { it.tag == selected }?.ownName
    ListItem(
        headlineContent = { Text(section.label, style = MaterialTheme.typography.titleMedium) },
        supportingContent = current?.takeIf { !open }?.let { { Text(it) } },
        modifier = Modifier
            .selectable(selected = open, role = Role.Button, enabled = enabled, onClick = onToggle)
            .semantics { stateDescription = if (open) "▲" else "▼" }
    )
    if (open) {
        section.languages.forEach { LanguageRow(it, selected, onSelect) }
    }
    HorizontalDivider()
}

@Composable
private fun LanguageRow(entry: LanguageEntry, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = entry.tag == selected, role = Role.RadioButton, onClick = { onSelect(entry.tag) })
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = entry.tag == selected, onClick = null)
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(entry.ownName)
            entry.localName.takeIf { it != entry.ownName }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun rememberCatalog(): LanguageCatalog {
    val context = LocalContext.current
    return remember(context) { LanguageCatalog.load(context) }
}

/** The groups holding [languages], sorted by their label; their languages sorted by own name. */
@Composable
private fun rememberSections(languages: List<String>, catalog: LanguageCatalog, locale: Locale): List<LanguageSection> {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(languages, catalog, context, locale) {
        val collator = Collator.getInstance(locale)
        val names = languages.associateWith { AppLanguages.displayName(context, it) }
        fun entry(tag: String) =
            LanguageEntry(tag, names.getValue(tag), localName(tag, locale), catalog.englishName(tag).orEmpty())
        catalog.groups(languages)
            .map { (group, tags) ->
                LanguageSection(
                    group,
                    resources.getString(group.label),
                    sortedByName(tags, names, collator).map(::entry)
                )
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}

/** The user's country from the system locales, the SIM and the network (claude/main/localization.md §3). */
@Composable
private fun rememberCurrentCountry(): String? {
    val context = LocalContext.current
    return remember(context) {
        val system = android.content.res.Resources.getSystem().configuration.locales
        CountryLanguages.currentCountry(context, (0 until system.size()).map { system[it] })
    }
}

private data class LanguageSection(val group: LanguageGroup, val label: String, val languages: List<LanguageEntry>)

/**
 * A language with its own name, its name in the app language from the platform's language names (ICU), and its
 * English name from the catalog; all three are searchable, because ICU has no name for some languages in some app
 * languages.
 */
private class LanguageEntry(val tag: String, val ownName: String, val localName: String, val englishName: String) {
    fun matches(search: TextSearch, query: String) =
        listOf(ownName, localName, englishName).any { search.matches(it, query) }
}

/** The language's name in the app language, e.g. "Hindi" or "Hindi (Latin)" in English. */
private fun localName(tag: String, appLocale: Locale): String =
    Locale.forLanguageTag(tag).getDisplayName(appLocale).replaceFirstChar { it.titlecase(appLocale) }

/** Alphabetical by own name, each Latin variant right after its language. */
private fun sortedByName(tags: List<String>, names: Map<String, String>, collator: Collator): List<String> {
    val bases = tags.filterNot { it.endsWith("-Latn") && it.removeSuffix("-Latn") in tags }
        .sortedWith { a, b -> collator.compare(names.getValue(a), names.getValue(b)) }
    return AppLanguages.ordered(bases + tags.filter { it !in bases })
}
