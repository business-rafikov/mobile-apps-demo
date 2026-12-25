package com.businessdatamanager.feature.tasks.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.forms.FormClips
import com.businessdatamanager.core.forms.FormPhotos
import com.businessdatamanager.core.forms.RecordFormActions
import com.businessdatamanager.core.forms.RecordFormFieldsSection
import com.businessdatamanager.core.forms.RecordFormScreen
import com.businessdatamanager.core.forms.RecordFormState
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.forms.RelatedField
import com.businessdatamanager.core.forms.contactActions
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.SearchableListDialog
import com.businessdatamanager.core.ui.component.SelectionAction
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.tasks.TaskFields

/** The task form (`claude/features/tasks.md`, *Task form*). */
@Composable
internal fun TaskFormScreen(
    title: String,
    navigation: SectionNavigation,
    state: RecordFormState,
    actions: RecordFormActions,
    content: TaskFormContent,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) = RecordFormScreen(title, navigation, state, actions, content.media.state, modifier, snackbar) { enabled ->
    if (!state.isNew) DoneField(state, enabled, actions)
    RecordFormFieldsSection(TaskFields.shown, content.reader, state, content.currency, enabled, actions)
    AssigneeField(
        choice = content.contacts,
        selected = state.list(TaskFields.ASSIGNEE).firstOrNull(),
        enabled = enabled,
        actions = contactActions(content.createContact(TaskFields.ASSIGNEE, true)),
        onChange = { actions.onListChange(TaskFields.ASSIGNEE, listOfNotNull(it)) }
    )
    RelatedField(
        choice = content.contacts,
        selected = state.ids(TaskFields.CONTACTS),
        enabled = enabled,
        actions = contactActions(content.createContact(TaskFields.CONTACTS, false)),
        onChange = { actions.onListChange(TaskFields.CONTACTS, it) }
    )
    content.items(enabled)
    FormPhotos(stringResource(R.string.form_photos_label), content.media, enabled)
    FormClips(stringResource(R.string.form_clips_label), content.media, enabled)
}

@Composable
private fun DoneField(state: RecordFormState, enabled: Boolean, actions: RecordFormActions) {
    val done = (state.inputs[TaskFields.DONE] as? FieldInput.Bool)?.value == true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(done, enabled, Role.Checkbox) {
                actions.onInputChange(TaskFields.DONE, FieldInput.Bool(it))
            }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = done, onCheckedChange = null, enabled = enabled)
        Text(stringResource(R.string.tasks_done_label), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The one assigned contact: its name, Choose and Clear. */
@Composable
private fun AssigneeField(
    choice: RelatedChoice,
    selected: String?,
    enabled: Boolean,
    actions: List<SelectionAction>,
    onChange: (String?) -> Unit
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.tasks_assignee_label)
    val name = choice.entries.firstOrNull { it.key == selected }?.label
    LabeledGroup(label, error = null) {
        Text(name ?: stringResource(R.string.form_value_not_set))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { choosing = true }, enabled = enabled) {
                Text(stringResource(R.string.tasks_assignee_choose))
            }
            if (name != null) {
                TextButton(onClick = { onChange(null) }, enabled = enabled) {
                    Text(stringResource(R.string.form_action_clear))
                }
            }
        }
    }
    if (choosing) {
        SearchableListDialog(
            title = label,
            entries = choice.entries,
            selectedKey = selected,
            onSelect = {
                choosing = false
                onChange(it)
            },
            onDismiss = { choosing = false },
            actions = actions
        )
    }
}
