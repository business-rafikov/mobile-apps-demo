package com.businessdatamanager.feature.capture

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.FormClips
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.FormPhotos
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.forms.RelatedField
import com.businessdatamanager.core.forms.ResumeCard
import com.businessdatamanager.core.forms.contactActions
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.component.DeleteButton
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.FormError
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.form.FormUiState
import com.businessdatamanager.core.ui.form.GeneratedForm
import com.businessdatamanager.core.ui.form.fieldLabel
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.phone.PhoneSupport
import com.businessdatamanager.core.ui.section.DiscardDialog
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import java.util.Currency

/**
 * The update form of an item: the generated form and Save, and for an existing item Delete
 * (`claude/features/capture.md`, *Item form*). Back and Home with unsaved entries ask before throwing them away.
 */
@Composable
internal fun CaptureScreen(
    title: String,
    navigation: SectionNavigation,
    fields: List<FieldDefinition>,
    calculations: @Composable (RecordValues) -> Unit,
    reader: FormReader,
    state: CaptureUiState,
    currency: Currency?,
    phoneSupport: PhoneSupport,
    snackbar: SnackbarHostState,
    onInputChange: (FieldId, FieldInput) -> Unit,
    onBlur: (FieldId) -> Unit,
    onSave: () -> Unit,
    onResume: () -> Unit,
    onDismissResumable: () -> Unit,
    onDiscard: () -> Unit,
    media: FormMedia,
    onReadScan: (FieldId) -> Unit,
    onDelete: (() -> Unit)?,
    related: RelatedChoices,
    onRelatedChange: (categories: Set<String>?, contacts: Set<String>?) -> Unit,
    createContact: CreateContact,
    modifier: Modifier = Modifier
) {
    val environment = FormEnvironment(formattingLocale(), currency)
    val reading = remember(state.inputs, environment) { reader.read(state.inputs, environment) }
    val shownErrors = reading.errors.filterKeys { state.saveAttempted || it in state.touched }
    var leaving by rememberSaveable { mutableStateOf<LeaveTarget?>(null) }
    val guarded = state.dirty && !state.saving
    val leave = { target: LeaveTarget -> if (guarded) leaving = target else target.go(navigation) }
    BackHandler(enabled = guarded) { leaving = LeaveTarget.BACK }
    val enabled = !state.saving && !media.state.busy

    SectionScaffold(
        title = title,
        navigation = SectionNavigation(onBack = { leave(LeaveTarget.BACK) }, onHome = { leave(LeaveTarget.HOME) }),
        modifier = modifier.fillMaxSize(),
        snackbar = snackbar
    ) { padding ->
        when {
            state.missing -> MissingItem(Modifier.padding(padding))

            state.loading -> LoadingState(Modifier.padding(padding))

            else -> FormContent(
                padding, fields, state, environment, shownErrors, reading.values, phoneSupport, enabled,
                FormCallbacks(onInputChange, onBlur, onSave, onResume, onDismissResumable, onReadScan, onDelete),
                media, RelatedInput(related, onRelatedChange, createContact)
            ) { calculations(reading.values) }
        }
    }

    leaving?.let { target ->
        DiscardDialog(
            text = stringResource(R.string.capture_unsaved_body),
            onDiscard = {
                leaving = null
                onDiscard()
                target.go(navigation)
            },
            onKeep = { leaving = null }
        )
    }
}

/** The displayed names of the Categories and Contacts sections, the labels of the item's related records. */
class RelatedTitles(val categories: String, val contacts: String)

/** The categories and contacts of the item form. */
internal class RelatedChoices(val categories: RelatedChoice, val contacts: RelatedChoice)

/** The related-record controls' lists and what they call. */
private class RelatedInput(
    val choices: RelatedChoices,
    val onChange: (categories: Set<String>?, contacts: Set<String>?) -> Unit,
    val createContact: CreateContact
)

/** What the form's controls call. */
private class FormCallbacks(
    val onInputChange: (FieldId, FieldInput) -> Unit,
    val onBlur: (FieldId) -> Unit,
    val onSave: () -> Unit,
    val onResume: () -> Unit,
    val onDismissResumable: () -> Unit,
    val onReadScan: (FieldId) -> Unit,
    val onDelete: (() -> Unit)?
)

@Composable
@Suppress("LongParameterList") // One parameter per part of the form's state.
private fun FormContent(
    padding: PaddingValues,
    fields: List<FieldDefinition>,
    state: CaptureUiState,
    environment: FormEnvironment,
    shownErrors: Map<FieldId, FormError>,
    values: RecordValues,
    phoneSupport: PhoneSupport,
    enabled: Boolean,
    callbacks: FormCallbacks,
    media: FormMedia,
    related: RelatedInput,
    calculations: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        state.resumable?.let {
            ResumeCard(it.updatedAt, existing = state.staging != null, enabled = !state.saving) { resume ->
                if (resume) callbacks.onResume() else callbacks.onDismissResumable()
            }
        }
        GeneratedForm(
            fields = fields,
            state = FormUiState(state.inputs, shownErrors, values),
            environment = environment,
            phoneSupport = phoneSupport,
            enabled = enabled,
            onInputChange = callbacks.onInputChange,
            onBlur = callbacks.onBlur,
            onReadScan = callbacks.onReadScan,
            mediaField = { field -> MediaField(field, state, media, enabled) }
        )
        calculations()
        RelatedField(related.choices.categories, state.categories, enabled) { related.onChange(it, null) }
        RelatedField(related.choices.contacts, state.contacts, enabled, contactActions(related.createContact)) {
            related.onChange(null, it)
        }
        BusyButton(
            text = stringResource(R.string.capture_action_save),
            busy = state.saving,
            enabled = !media.state.busy && !media.state.audio.recording,
            onClick = callbacks.onSave,
            modifier = Modifier.fillMaxWidth()
        )
        callbacks.onDelete?.let { onDelete ->
            DeleteButton(
                onClick = onDelete,
                enabled = enabled && !media.state.audio.recording,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** The edited item was deleted meanwhile, e.g. by retention; Back returns to the list. */
@Composable
private fun MissingItem(modifier: Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.records_missing), textAlign = TextAlign.Center)
    }
}

@Composable
private fun MediaField(field: FieldDefinition, state: CaptureUiState, media: FormMedia, enabled: Boolean) {
    when (field.type) {
        FieldType.PHOTO -> FormPhotos(fieldLabel(field), media, enabled, state.saveAttempted)
        FieldType.AUDIO -> FormClips(fieldLabel(field), media, enabled, state.saveAttempted)
        else -> Unit
    }
}

/** Where Back or Home leads once the unsaved entries are thrown away or there are none. */
private enum class LeaveTarget {
    BACK,
    HOME;

    fun go(navigation: SectionNavigation) = if (this == BACK) navigation.onBack() else navigation.onHome()
}
