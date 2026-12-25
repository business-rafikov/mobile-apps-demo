package com.businessdatamanager.core.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * A long selection list with a search field on top (`claude/features/capture.md`, *Selecting related records*): the
 * search filters as the user types; [recent] entries form a block of their own above the full list while the search is
 * empty. [entries] come already sorted with the locale collator. The selected entry stays marked while filtering.
 */
@Composable
fun SearchableListDialog(
    title: String,
    entries: List<SelectionEntry>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    recent: List<SelectionEntry> = emptyList(),
    recentHeading: String? = null,
    allHeading: String? = null,
    actions: List<SelectionAction> = emptyList()
) {
    SearchableDialog(
        title = title,
        entries = entries,
        actions = actions,
        onDone = null,
        onDismiss = onDismiss,
        onActionClosed = onDismiss,
        above = { query ->
            if (query.isBlank() && recent.isNotEmpty()) {
                recentHeading?.let { item { BlockHeading(it) } }
                items(recent, key = { "recent-${it.key}" }) { entry ->
                    EntryRow(entry, entry.key == selectedKey) { onSelect(entry.key) }
                }
                item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
                allHeading?.let { item { BlockHeading(it) } }
            }
        }
    ) { entry -> EntryRow(entry, entry.key == selectedKey) { onSelect(entry.key) } }
}

@Composable
private fun BlockHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(vertical = 4.dp).semantics { heading() }
    )
}

@Composable
private fun EntryRow(entry: SelectionEntry, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = entry.label,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (selected) FontWeight.Bold else null,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 12.dp)
    )
}
