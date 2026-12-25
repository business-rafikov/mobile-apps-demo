package com.businessdatamanager.feature.categories.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryDeletionImpact
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.component.DeleteButton
import com.businessdatamanager.core.ui.component.SearchableListDialog
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.section.SectionForm
import com.businessdatamanager.core.ui.section.SectionFormStatus
import com.businessdatamanager.core.ui.section.SectionFormTexts
import com.businessdatamanager.core.ui.section.SectionNavigation

/**
 * The form of a category (`claude/features/categories.md`): its name, its parent (none = top level), Save, and for an
 * existing category Delete. Back and Home with unsaved changes ask before discarding them.
 *
 * @param matches whether a parent's name matches the typed search text
 */
@Composable
internal fun CategoryFormScreen(
    title: String,
    navigation: SectionNavigation,
    state: CategoryFormState,
    parents: List<Category>,
    actions: CategoryFormActions,
    matches: (String, String) -> Boolean,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) {
    SectionForm(
        texts = SectionFormTexts(
            title,
            stringResource(R.string.categories_missing),
            stringResource(R.string.categories_unsaved_body)
        ),
        navigation = navigation,
        status = SectionFormStatus(state.loading, state.missing, state.saving, state.dirty),
        modifier = modifier,
        snackbar = snackbar
    ) {
        NameField(state, actions)
        ParentField(state, parents, actions.onParentChange, matches)
        BusyButton(
            text = stringResource(R.string.capture_action_save),
            busy = state.saving,
            onClick = actions.onSave,
            modifier = Modifier.fillMaxWidth()
        )
        actions.onDelete?.let { onDelete ->
            DeleteButton(onClick = onDelete, enabled = !state.saving, modifier = Modifier.fillMaxWidth())
        }
    }
    state.deletion?.let { DeleteCategoryDialog(it, state.deleting, actions) }
}

@Composable
private fun NameField(state: CategoryFormState, actions: CategoryFormActions) {
    var focused by rememberSaveable { mutableStateOf(false) }
    val error = state.nameError?.takeIf { state.showNameError }
    OutlinedTextField(
        value = state.name,
        onValueChange = actions.onNameChange,
        label = { Text(stringResource(R.string.form_label_required, stringResource(R.string.categories_name_label))) },
        singleLine = true,
        enabled = !state.saving,
        isError = error != null,
        supportingText = error?.let {
            {
                Text(
                    when (it) {
                        NameError.REQUIRED -> stringResource(R.string.form_error_required)

                        NameError.TOO_LONG -> pluralStringResource(
                            R.plurals.form_error_too_long,
                            CategoryFormState.MAX_NAME,
                            CategoryFormState.MAX_NAME
                        )
                    }
                )
            }
        },
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (focused && !it.isFocused) actions.onNameBlur()
            focused = it.isFocused
        }
    )
}

/** The parent: a button showing it, opening the searchable list of top-level categories with "None" first. */
@Composable
private fun ParentField(
    state: CategoryFormState,
    parents: List<Category>,
    onChange: (String?) -> Unit,
    matches: (String, String) -> Boolean
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val none = stringResource(R.string.categories_parent_none)
    val current = parents.firstOrNull { it.id == state.parentId }?.name ?: none
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.categories_parent_label))
        OutlinedButton(
            onClick = { choosing = true },
            enabled = !state.hasChildren && !state.saving,
            modifier = Modifier.fillMaxWidth()
        ) { Text(current) }
        if (state.hasChildren) Text(stringResource(R.string.categories_parent_locked))
    }
    if (choosing) {
        val entries = listOf(SelectionEntry(NONE_KEY, none) { matches(none, it) }) +
            parents.map { parent -> SelectionEntry(parent.id, parent.name) { matches(parent.name, it) } }
        SearchableListDialog(
            title = stringResource(R.string.categories_parent_label),
            entries = entries,
            selectedKey = state.parentId ?: NONE_KEY,
            onSelect = { key ->
                choosing = false
                onChange(key.takeIf { it != NONE_KEY })
            },
            onDismiss = { choosing = false }
        )
    }
}

/** Asks before deleting; names what goes with the category, and that the items stay. */
@Composable
internal fun DeleteCategoryDialog(impact: CategoryDeletionImpact, deleting: Boolean, actions: CategoryFormActions) {
    AlertDialog(
        onDismissRequest = { if (!deleting) actions.onCancelDelete() },
        title = { Text(stringResource(R.string.categories_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.categories_delete_body))
                if (impact.subcategories > 0) {
                    Text(stringResource(R.string.categories_delete_subcategories, impact.subcategories))
                }
                if (impact.linkedItems > 0) Text(stringResource(R.string.categories_delete_items, impact.linkedItems))
            }
        },
        confirmButton = {
            BusyButton(
                text = stringResource(R.string.common_action_delete),
                busy = deleting,
                onClick = actions.onConfirmDelete
            )
        },
        dismissButton = {
            TextButton(onClick = actions.onCancelDelete, enabled = !deleting) {
                Text(stringResource(R.string.common_action_cancel))
            }
        }
    )
}

/** The key of "None (top level)" in the parent list; category IDs are UUIDs, so it never clashes. */
private const val NONE_KEY = "none"
