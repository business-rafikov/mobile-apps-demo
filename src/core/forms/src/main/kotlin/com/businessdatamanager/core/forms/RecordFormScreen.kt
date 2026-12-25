package com.businessdatamanager.core.forms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.component.DeleteButton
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency

/**
 * The frame of a common record's form (`claude/main/ui.md`, *Section lists*): the offered draft, the form's [body],
 * Save and, for an existing record, Delete with its confirmation. Back and Home with unsaved entries ask before
 * throwing them away. [body] gets whether its controls are enabled.
 */
@Composable
fun RecordFormScreen(
    title: String,
    navigation: SectionNavigation,
    state: RecordFormState,
    actions: RecordFormActions,
    media: FormMediaState,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null,
    body: @Composable (enabled: Boolean) -> Unit
) {
    val enabled = !state.saving && !media.busy
    SectionForm(
        texts = SectionFormTexts(
            title,
            stringResource(R.string.records_missing),
            stringResource(R.string.capture_unsaved_body)
        ),
        navigation = navigation,
        status = SectionFormStatus(state.loading, state.missing, state.saving, state.dirty),
        modifier = modifier,
        snackbar = snackbar,
        onDiscard = actions.onDiscard
    ) {
        state.resumable?.let { ResumeCard(it.updatedAt, existing = !state.isNew, enabled, actions.onResumable) }
        body(enabled)
        BusyButton(
            text = stringResource(R.string.capture_action_save),
            busy = state.saving,
            enabled = !media.busy && !media.audio.recording,
            onClick = actions.onSave,
            modifier = Modifier.fillMaxWidth()
        )
        if (!state.isNew) {
            DeleteButton(
                onClick = actions.onDelete,
                enabled = enabled && !media.audio.recording,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    state.deletion?.let { DeleteRecordDialog(it, state.deleting, actions.onConfirmDelete, actions.onCancelDelete) }
}

/** Generated fields of a [RecordFormScreen]; errors show once a field was left or a save was refused. */
@Composable
fun RecordFormFieldsSection(
    fields: List<FieldDefinition>,
    reader: FormReader,
    state: RecordFormState,
    currency: Currency?,
    enabled: Boolean,
    actions: RecordFormActions
) {
    val environment = FormEnvironment(formattingLocale(), currency)
    val reading = remember(state.inputs, environment) { reader.read(state.inputs, environment) }
    GeneratedForm(
        fields = fields,
        state = FormUiState(
            state.inputs,
            reading.errors.filterKeys { state.saveAttempted || it in state.touched },
            reading.values
        ),
        environment = environment,
        phoneSupport = PhoneSupport(),
        enabled = enabled,
        onInputChange = actions.onInputChange,
        onBlur = actions.onBlur,
        onReadScan = null
    )
}

/** Closes the form after saving or deleting, and shows its short messages. */
@Composable
fun RecordFormMessages(viewModel: RecordFormViewModel, snackbar: SnackbarHostState, onClose: () -> Unit) {
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                RecordFormEvent.CLOSE -> onClose()

                RecordFormEvent.SAVE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.capture_save_failed))

                RecordFormEvent.STORAGE_FULL ->
                    snackbar.showSnackbar(resources.getString(R.string.errors_storage_full))

                RecordFormEvent.DELETE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.records_delete_failed))
            }
        }
    }
    MediaMessages(viewModel.attachments, snackbar)
}

/** Offers an unsaved new record, or for an [existing] one its unsaved changes (`claude/features/capture.md`). */
@Composable
fun ResumeCard(updatedAt: Instant, existing: Boolean, enabled: Boolean, onResumable: (Boolean) -> Unit) {
    val time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(formattingLocale())
        .format(updatedAt.atZone(ZoneId.systemDefault()))
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val text = if (existing) R.string.capture_draft_resume_changes_text else R.string.capture_draft_resume_text
            Text(stringResource(text, time), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onResumable(true) }, enabled = enabled) {
                    Text(stringResource(R.string.capture_draft_resume))
                }
                TextButton(onClick = { onResumable(false) }, enabled = enabled) {
                    Text(stringResource(R.string.capture_draft_discard))
                }
            }
        }
    }
}

/** Confirms a delete with the numbers of what goes with the record; Delete shows the busy indicator while it runs. */
@Composable
fun DeleteRecordDialog(deletion: RecordDeletion, deleting: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        title = { Text(stringResource(R.string.records_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.records_delete_body))
                if (deletion.photos > 0) Text(stringResource(R.string.records_delete_photos, deletion.photos))
                if (deletion.clips > 0) Text(stringResource(R.string.records_delete_clips, deletion.clips))
                if (deletion.links > 0) Text(stringResource(R.string.categories_delete_items, deletion.links))
            }
        },
        confirmButton = {
            BusyButton(text = stringResource(R.string.common_action_delete), busy = deleting, onClick = onConfirm)
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deleting) { Text(stringResource(R.string.common_action_cancel)) }
        }
    )
