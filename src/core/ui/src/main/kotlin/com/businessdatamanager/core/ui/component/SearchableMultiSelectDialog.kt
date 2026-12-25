package com.businessdatamanager.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Choosing several entries of a list with a search field on top (`claude/features/capture.md`, *Selecting related
 * records*): the search filters as the user types, each entry has a check box, and the checked entries stay checked
 * while filtering. Done returns the checked keys, as does an action; Cancel keeps the earlier choice. [entries] come
 * already sorted.
 */
@Composable
fun SearchableMultiSelectDialog(
    title: String,
    entries: List<SelectionEntry>,
    selectedKeys: Set<String>,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    actions: List<SelectionAction> = emptyList()
) {
    var checked by rememberSaveable { mutableStateOf(ArrayList(selectedKeys)) }
    val done = { onDone(checked.toSet()) }
    SearchableDialog(
        title = title,
        entries = entries,
        actions = actions,
        onDone = done,
        onDismiss = onDismiss,
        onActionClosed = done
    ) { entry ->
        SelectionCheckRow(entry.label, entry.key in checked) { on ->
            checked = ArrayList(if (on) checked + entry.key else checked - entry.key)
        }
    }
}
