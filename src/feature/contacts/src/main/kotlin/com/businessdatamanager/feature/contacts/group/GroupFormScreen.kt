package com.businessdatamanager.feature.contacts.group

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.businessdatamanager.core.data.CommonLimits
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.component.DeleteButton
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.section.SectionForm
import com.businessdatamanager.core.ui.section.SectionFormStatus
import com.businessdatamanager.core.ui.section.SectionFormTexts
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.contacts.label

/**
 * The form of a group (`claude/features/contacts.md`, *Groups*): its name, its type, the number of members (read
 * only), Save and, for an existing group, Delete. Back and Home with unsaved changes ask before discarding them.
 */
@Composable
internal fun GroupFormScreen(
    title: String,
    navigation: SectionNavigation,
    state: GroupFormState,
    actions: GroupFormActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) {
    SectionForm(
        texts = SectionFormTexts(
            title,
            stringResource(R.string.contacts_group_missing),
            stringResource(R.string.contacts_group_unsaved_body)
        ),
        navigation = navigation,
        status = SectionFormStatus(state.loading, state.missing, state.saving, state.dirty),
        modifier = modifier,
        snackbar = snackbar
    ) { FormBody(state, actions) }
    state.deletion?.let { members -> DeleteGroupDialog(members, state.deleting, actions) }
}

@Composable
private fun FormBody(state: GroupFormState, actions: GroupFormActions) {
    var focused by rememberSaveable { mutableStateOf(false) }
    val error = state.nameInvalid && state.showNameError
    OutlinedTextField(
        value = state.name,
        onValueChange = actions.onNameChange,
        label = { Text(stringResource(R.string.form_label_required, stringResource(R.string.categories_name_label))) },
        singleLine = true,
        enabled = !state.saving,
        isError = error,
        supportingText = if (error) {
            {
                Text(
                    if (state.name.isBlank()) {
                        stringResource(R.string.form_error_required)
                    } else {
                        pluralStringResource(R.plurals.form_error_too_long, CommonLimits.NAME, CommonLimits.NAME)
                    }
                )
            }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (focused && !it.isFocused) actions.onNameBlur()
            focused = it.isFocused
        }
    )
    TypeField(state.type, enabled = !state.saving, onChange = actions.onTypeChange)
    Text(stringResource(R.string.contacts_group_members, state.members))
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

/** The group's type: a button with its label opening the menu of every type. */
@Composable
private fun TypeField(type: GroupType, enabled: Boolean, onChange: (GroupType) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    LabeledGroup(stringResource(R.string.contacts_group_type_label), error = null) {
        Box {
            OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(type.label))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                GroupType.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(stringResource(option.label)) },
                        onClick = {
                            open = false
                            onChange(option)
                        }
                    )
                }
            }
        }
    }
}

/** Asks before deleting; with members, says how many and that the contacts stay. */
@Composable
private fun DeleteGroupDialog(members: Int, deleting: Boolean, actions: GroupFormActions) {
    AlertDialog(
        onDismissRequest = { if (!deleting) actions.onCancelDelete() },
        title = { Text(stringResource(R.string.contacts_group_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.contacts_group_delete_body))
                if (members > 0) Text(stringResource(R.string.contacts_group_members, members))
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
