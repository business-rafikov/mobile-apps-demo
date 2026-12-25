package com.businessdatamanager.feature.contacts.contact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.ContactDeletionImpact
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.component.DeleteButton
import com.businessdatamanager.core.ui.component.MultiChoiceField
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.form.FormUiState
import com.businessdatamanager.core.ui.form.GeneratedForm
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.phone.PhoneSupport
import com.businessdatamanager.core.ui.section.SectionForm
import com.businessdatamanager.core.ui.section.SectionFormStatus
import com.businessdatamanager.core.ui.section.SectionFormTexts
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.contacts.ContactFields
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the contact form's controls call. */
internal class ContactFormActions(
    val onInputChange: (FieldId, FieldInput) -> Unit,
    val onBlur: (FieldId) -> Unit,
    val onGroupsChange: (Set<String>) -> Unit,
    val onAddMessenger: (FieldId) -> Unit,
    val onRemoveLink: () -> Unit,
    val onPickPhoneContact: (() -> Unit)?,
    val onTakeOver: (name: Boolean, phone: Boolean) -> Unit,
    val onResumable: (Boolean) -> Unit,
    val onSave: () -> Unit,
    val onDiscard: () -> Unit,
    val onDelete: (() -> Unit)?,
    val onCancelDelete: () -> Unit,
    val onConfirmDelete: () -> Unit
)

/** What the contact form shows besides its state. */
internal class ContactFormContent(
    val reader: FormReader,
    val messengers: List<FieldDefinition>,
    val groupsLabel: String,
    val groups: List<SelectionEntry>,
    val phoneSupport: PhoneSupport,
    val phoneText: (String) -> String
)

/**
 * The form of a contact (`claude/features/contacts.md`, *Contact form*): Choose from phone contacts (new contacts),
 * the name, the phone number, the messengers that are filled or added, the groups, Save and, for an existing contact,
 * Delete. Back and Home with unsaved changes ask before discarding them.
 */
@Composable
internal fun ContactFormScreen(
    title: String,
    navigation: SectionNavigation,
    state: ContactFormState,
    content: ContactFormContent,
    actions: ContactFormActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) {
    SectionForm(
        texts = SectionFormTexts(
            title,
            stringResource(R.string.contacts_missing),
            stringResource(R.string.contacts_unsaved_body)
        ),
        navigation = navigation,
        status = SectionFormStatus(state.loading, state.missing, state.saving, state.dirty),
        modifier = modifier,
        snackbar = snackbar,
        onDiscard = actions.onDiscard
    ) { FormBody(state, content, actions) }
    state.deletion?.let { DeleteContactDialog(it, state.deleting, actions) }
}

@Composable
private fun FormBody(state: ContactFormState, content: ContactFormContent, actions: ContactFormActions) {
    val enabled = !state.saving
    state.resumable?.let { ResumeNote(it, enabled, actions.onResumable) }
    state.offer?.let { TakeOverNote(it, state, content, actions.onTakeOver) }
    actions.onPickPhoneContact?.let { pick ->
        OutlinedButton(onClick = pick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.contacts_from_phone))
        }
    }
    val environment = FormEnvironment(formattingLocale(), null)
    val fields = listOf(ContactFields.name, ContactFields.phone) + content.messengers
    val reading = remember(state.inputs, environment) { content.reader.read(state.inputs, environment) }
    GeneratedForm(
        fields = fields,
        state = FormUiState(
            state.inputs,
            reading.errors.filterKeys { state.saveAttempted || it in state.touched },
            reading.values
        ),
        environment = environment,
        phoneSupport = content.phoneSupport,
        enabled = enabled,
        onInputChange = actions.onInputChange,
        onBlur = actions.onBlur,
        onReadScan = null
    )
    AddMessenger(ContactFields.messengers - content.messengers.toSet(), enabled, actions.onAddMessenger)
    if (state.deviceKey != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.contacts_device_link), modifier = Modifier.weight(1f))
            TextButton(onClick = actions.onRemoveLink, enabled = enabled) {
                Text(stringResource(R.string.contacts_device_unlink))
            }
        }
    }
    MultiChoiceField(
        label = content.groupsLabel,
        entries = content.groups,
        selected = state.groups,
        noneText = stringResource(R.string.contacts_groups_none),
        chooseText = stringResource(R.string.contacts_groups_choose),
        enabled = enabled,
        onChange = actions.onGroupsChange
    )
    BusyButton(
        text = stringResource(R.string.capture_action_save),
        busy = state.saving,
        onClick = actions.onSave,
        modifier = Modifier.fillMaxWidth()
    )
    actions.onDelete?.let { onDelete ->
        DeleteButton(onClick = onDelete, enabled = enabled, modifier = Modifier.fillMaxWidth())
    }
}

/** Add messenger: a menu of the messaging services not shown yet. */
@Composable
private fun AddMessenger(hidden: List<FieldDefinition>, enabled: Boolean, onAdd: (FieldId) -> Unit) {
    if (hidden.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = enabled) {
            Text(stringResource(R.string.contacts_add_messenger))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            hidden.forEach { field ->
                DropdownMenuItem(
                    text = { Text(stringResource(field.label.resId)) },
                    onClick = {
                        open = false
                        onAdd(field.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun ResumeNote(draft: ResumableContactDraft, enabled: Boolean, onResumable: (Boolean) -> Unit) {
    val locale = formattingLocale()
    val time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .format(draft.updatedAt.atZone(ZoneId.systemDefault()))
    Note(stringResource(R.string.capture_draft_resume_changes_text, time)) {
        TextButton(onClick = { onResumable(true) }, enabled = enabled) {
            Text(stringResource(R.string.capture_draft_resume))
        }
        TextButton(onClick = { onResumable(false) }, enabled = enabled) {
            Text(stringResource(R.string.capture_draft_discard))
        }
    }
}

/** A phone contact picked again: take over its name and/or number, each only when it differs. */
@Composable
private fun TakeOverNote(
    offer: PickedContact,
    state: ContactFormState,
    content: ContactFormContent,
    onTakeOver: (Boolean, Boolean) -> Unit
) {
    val currentName = (state.inputs[ContactFields.NAME] as? FieldInput.Text)?.text
    val currentPhone = (state.inputs[ContactFields.PHONE] as? FieldInput.Phone)?.text
    Note(stringResource(R.string.contacts_offer_text)) {
        if (offer.name != currentName) {
            TextButton(onClick = { onTakeOver(true, false) }) {
                Text(stringResource(R.string.contacts_offer_use_name, offer.name))
            }
        }
        val phone = offer.phone
        if (phone != null && phone != currentPhone) {
            TextButton(onClick = { onTakeOver(false, true) }) {
                Text(stringResource(R.string.contacts_offer_use_phone, content.phoneText(phone)))
            }
        }
        TextButton(onClick = { onTakeOver(false, false) }) { Text(stringResource(R.string.common_action_cancel)) }
    }
}

@Composable
private fun Note(text: String, buttons: @Composable () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            buttons()
        }
    }
}

/** Asks before deleting; warns with what is in use: tasks assigned to the contact and linked records. */
@Composable
private fun DeleteContactDialog(impact: ContactDeletionImpact, deleting: Boolean, actions: ContactFormActions) {
    AlertDialog(
        onDismissRequest = { if (!deleting) actions.onCancelDelete() },
        title = { Text(stringResource(R.string.contacts_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.contacts_delete_body))
                if (impact.assignedTasks > 0) {
                    Text(stringResource(R.string.contacts_delete_tasks, impact.assignedTasks))
                }
                if (impact.relatedTasks > 0) {
                    Text(stringResource(R.string.contacts_delete_related_tasks, impact.relatedTasks))
                }
                if (impact.relatedItems > 0) {
                    Text(stringResource(R.string.categories_delete_items, impact.relatedItems))
                }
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
