package com.businessdatamanager.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.language.AppLanguages
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import com.businessdatamanager.core.ui.security.EncryptionLawWarning

/**
 * The Settings page (`claude/main/ui.md`, *Settings section*): every setting on one page, changed in place, with a
 * filter by setting name on top.
 *
 * @param groups `null` while the settings load
 * @param search matches the setting names
 * @param startAt scrolls to this group once
 */
@Composable
internal fun SettingsScreen(
    title: String,
    navigation: SectionNavigation,
    groups: List<SettingGroup>?,
    search: TextSearch,
    foldDiacritics: Boolean,
    modifier: Modifier = Modifier,
    initialFilter: String = "",
    startAt: (SettingGroup) -> Boolean = { false },
    snackbar: SnackbarHostState? = null
) {
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var openIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val scroll = rememberScrollState()
    // The order never changes, so the position stands for the entry; translated names need not be unique.
    val entries = groups.orEmpty().flatMap { it.entries }
    val open = openIndex?.let(entries::getOrNull) as? SettingEntry.Value
    val close = { openIndex = null }
    val language = open?.editor as? SettingEditor.Language
    if (open != null && language != null) {
        LanguagePage(open.name, navigation, language, onClose = close, modifier = modifier)
        return
    }

    SectionScaffold(title = title, navigation = navigation, modifier = modifier, snackbar = snackbar) { padding ->
        if (groups == null) {
            LoadingState(Modifier.padding(padding))
            return@SectionScaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(bottom = 16.dp)) {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                label = { Text(stringResource(R.string.common_search_label)) },
                leadingIcon = { IllustratedIcon(Illustration.SEARCH, contentDescription = null, size = 18.dp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            SettingList(groups.matching(filter, search), startAt, onOpen = { openIndex = entries.indexOf(it) })
        }
    }
    open?.let { SettingEditorDialog(it.name, it.editor, foldDiacritics, onClose = close) }
}

/** The groups with only the entries whose name contains [filter]; groups without one are left out. */
internal fun List<SettingGroup>.matching(filter: String, search: TextSearch): List<SettingGroup> =
    if (filter.isBlank()) {
        this
    } else {
        map { group -> group.with(group.entries.filter { search.matches(it.name, filter) }) }
            .filter { it.entries.isNotEmpty() }
    }

@Composable
private fun SettingList(
    groups: List<SettingGroup>,
    startAt: (SettingGroup) -> Boolean,
    onOpen: (SettingEntry) -> Unit
) {
    if (groups.isEmpty()) Text(stringResource(R.string.common_search_nothing_found), Modifier.padding(16.dp))
    groups.forEachIndexed { index, group ->
        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
        GroupHeader(group, scrollHere = startAt(group))
        group.entries.forEach { entry ->
            when (entry) {
                is SettingEntry.Toggle -> ToggleRow(entry)
                is SettingEntry.Value -> ValueRow(entry, onClick = { onOpen(entry) })
                is SettingEntry.Action -> ActionRow(entry)
                is SettingEntry.Info -> InfoRow(entry)
            }
        }
    }
}

@Composable
private fun GroupHeader(group: SettingGroup, scrollHere: Boolean) {
    val position = remember { BringIntoViewRequester() }
    var scrolled by rememberSaveable { mutableStateOf(false) }
    if (scrollHere && !scrolled) {
        LaunchedEffect(Unit) {
            // The heading goes to the top: the rectangle is as high as the screen could ever be.
            position.bringIntoView(Rect(0f, 0f, 1f, TO_THE_TOP))
            scrolled = true
        }
    }
    Column(Modifier.bringIntoViewRequester(position)) {
        Text(
            group.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() }
        )
        if (group.isSecurity) EncryptionLawWarning(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        group.explanation?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun ToggleRow(entry: SettingEntry.Toggle) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = entry.checked,
                enabled = entry.enabled,
                role = Role.Switch,
                onValueChange = entry.onChange
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(entry.name)
            entry.hint?.let { SupportingText(it) }
        }
        Switch(checked = entry.checked, onCheckedChange = null, enabled = entry.enabled)
    }
}

@Composable
private fun ActionRow(entry: SettingEntry.Action) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .clickable(role = Role.Button, onClick = entry.onClick)
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
) { Text(entry.name, color = MaterialTheme.colorScheme.primary) }

@Composable
private fun SupportingText(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun ValueRow(entry: SettingEntry.Value, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(entry.name)
        SupportingText(entry.value)
    }
}

@Composable
private fun InfoRow(entry: SettingEntry.Info) = Column(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .semantics(mergeDescendants = true) {}
) {
    if (entry.value == null) {
        SupportingText(entry.name)
    } else {
        Text(entry.name)
        SupportingText(entry.value)
    }
}

/** The grouped language list needs the full height; Back returns to the settings. */
@Composable
private fun LanguagePage(
    title: String,
    navigation: SectionNavigation,
    editor: SettingEditor.Language,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)
    SectionScaffold(title, SectionNavigation(onBack = onClose, onHome = navigation.onHome), modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            LanguageChoice(editor, AppLanguages.shipped, onClose)
        }
    }
}

private const val TO_THE_TOP = 100_000f
