package com.businessdatamanager.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R

/**
 * The frame of every selection list (`claude/features/capture.md`, *Selecting related records*): a scrolling list of
 * limited height with Cancel.
 *
 * @param onDone shows Done as well; `null` when a tap on an entry already chooses it
 */
@Composable
fun SelectionDialog(title: String, onDone: (() -> Unit)?, onDismiss: () -> Unit, content: LazyListScope.() -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { LazyColumn(modifier = Modifier.heightIn(max = LIST_MAX_HEIGHT), content = content) },
        confirmButton = {
            onDone?.let { TextButton(onClick = it) { Text(stringResource(R.string.common_action_done)) } }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
    )

/**
 * A [SelectionDialog] over [entries], which come already sorted: the search on top filters them as the user types.
 *
 * @param onActionClosed runs when one of the [actions] leaves the dialog
 * @param above blocks between the search and the entries, for the current search text
 */
@Composable
internal fun SearchableDialog(
    title: String,
    entries: List<SelectionEntry>,
    actions: List<SelectionAction>,
    onDone: (() -> Unit)?,
    onDismiss: () -> Unit,
    onActionClosed: () -> Unit,
    above: LazyListScope.(query: String) -> Unit = {},
    row: @Composable (SelectionEntry) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(entries, query) { if (query.isBlank()) entries else entries.filter { it.matches(query) } }
    SelectionDialog(title, onDone, onDismiss) {
        item { SelectionSearch(query) { query = it } }
        if (actions.isNotEmpty()) item { SelectionActionButtons(actions, query, onClosed = onActionClosed) }
        above(query)
        items(shown.size, key = { shown[it].key }) { row(shown[it]) }
        if (shown.isEmpty()) item { NothingFound() }
    }
}

/** The search field on top of a selection list. */
@Composable
fun SelectionSearch(query: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = query,
    onValueChange = onChange,
    label = { Text(stringResource(R.string.common_search_label)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
)

/** An entry with a check box in a list that selects several. */
@Composable
fun SelectionCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
        .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Checkbox(checked = checked, onCheckedChange = null)
    Text(label, style = MaterialTheme.typography.bodyLarge)
}

/** Shown when the search of a selection list matches nothing. */
@Composable
fun NothingFound() =
    Text(stringResource(R.string.common_search_nothing_found), modifier = Modifier.padding(vertical = 16.dp))

private val LIST_MAX_HEIGHT = 480.dp
