package com.businessdatamanager.core.ui.component

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.businessdatamanager.core.ui.form.LabeledGroup

/**
 * A form control that selects several related records (`claude/features/capture.md`, *Selecting related records*): the
 * chosen entries by name (or [noneText]) and a button that opens the searchable list with check boxes.
 */
@Composable
fun MultiChoiceField(
    label: String,
    entries: List<SelectionEntry>,
    selected: Set<String>,
    noneText: String,
    chooseText: String,
    enabled: Boolean,
    actions: List<SelectionAction> = emptyList(),
    onChange: (Set<String>) -> Unit
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val names = entries.filter { it.key in selected }.map { it.label }
    LabeledGroup(label, error = null) {
        Text(names.joinToString(", ").ifEmpty { noneText })
        OutlinedButton(
            onClick = { choosing = true },
            enabled =
                enabled && (entries.isNotEmpty() || actions.isNotEmpty())
        ) { Text(chooseText) }
    }
    if (choosing) {
        SearchableMultiSelectDialog(
            title = label,
            entries = entries,
            selectedKeys = selected,
            onDone = {
                choosing = false
                onChange(it)
            },
            onDismiss = { choosing = false },
            actions = actions
        )
    }
}
