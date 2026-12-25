package com.businessdatamanager.feature.capture

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalResources
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.MediaMessages
import com.businessdatamanager.core.forms.categoryChoice
import com.businessdatamanager.core.forms.contactChoice
import com.businessdatamanager.core.forms.mediaState
import com.businessdatamanager.core.forms.rememberAttachmentLaunchers
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.ui.display.FieldValueText
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import java.time.ZoneId
import java.util.Currency

/**
 * The update form of an item with its pickers, the camera, the microphone permission, code reading and Delete. An
 * existing item's title is its headline (the domain's first list field), otherwise [itemsTitle].
 */
@Composable
internal fun CaptureRouteScreen(
    viewModel: CaptureViewModel,
    newTitle: String,
    itemsTitle: String,
    relatedTitles: RelatedTitles,
    createContact: CreateContact,
    navigation: SectionNavigation,
    onSavedAndClosed: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val currency by viewModel.appCurrency.collectAsState()
    val phoneSupport by viewModel.phoneSupport.collectAsState()
    val savedValues by viewModel.savedValues.collectAsState()
    val deletion by viewModel.deletion.state.collectAsState()
    val allCategories by viewModel.allCategories.collectAsState()
    val allContacts by viewModel.allContacts.collectAsState()
    val locale = formattingLocale()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    Messages(viewModel, snackbar, navigation, onSavedAndClosed)
    MediaMessages(viewModel.attachments, snackbar)
    val launchers = rememberAttachmentLaunchers(viewModel.attachments, viewModel.fields)
    var scanField by rememberSaveable { mutableStateOf<String?>(null) }

    CaptureScreen(
        title = if (viewModel.isExisting) itemTitle(viewModel, savedValues, currency) ?: itemsTitle else newTitle,
        navigation = navigation,
        fields = viewModel.fields,
        calculations = { values ->
            CalculationResults(viewModel.calculations, values, rememberValueText(viewModel, currency))
        },
        reader = viewModel.reader,
        state = state,
        currency = currency,
        phoneSupport = phoneSupport,
        snackbar = snackbar,
        onInputChange = viewModel::onInputChange,
        onBlur = viewModel::onBlur,
        onSave = viewModel::save,
        onResume = viewModel::resume,
        onDismissResumable = viewModel::dismissResumable,
        onDiscard = viewModel::discard,
        media = FormMedia(viewModel.attachments.mediaState(), launchers.actions) { id ->
            viewModel.attachments.editor.thumbnail(id)?.asImageBitmap()
        },
        onReadScan = { scanField = it.value },
        onDelete = if (viewModel.isExisting) ({ viewModel.deletion.request(state.recordId) }) else null,
        related = RelatedChoices(
            categories = categoryChoice(relatedTitles.categories, allCategories, phoneSupport.foldDiacritics),
            contacts = contactChoice(relatedTitles.contacts, allContacts, phoneSupport.foldDiacritics, viewModel.phones)
        ),
        onRelatedChange = viewModel::onRelatedChange,
        createContact = createContact
    )

    deletion?.let {
        DeleteItemDialog(
            deletion = it,
            onConfirm = { viewModel.deletion.confirm(state.recordId) },
            onDismiss = viewModel.deletion::cancel
        )
    }

    ScanDialog(viewModel, scanField, launchers.pictures) { scanField = null }
    launchers.Dialogs()
}

/** The headline of an existing item, formatted like in the Items list; `null` while it has none. */
@Composable
private fun itemTitle(viewModel: CaptureViewModel, values: RecordValues?, currency: Currency?): String? {
    val text = rememberValueText(viewModel, currency)
    return remember(text, values) {
        val field = viewModel.titleField
        val value = field?.let { values?.get(it.id) }
        if (field == null || value == null || values == null) {
            null
        } else {
            text.format(field, value, values)
        }
    }
}

@Composable
private fun rememberValueText(viewModel: CaptureViewModel, currency: Currency?): FieldValueText {
    val resources = LocalResources.current
    val locale = formattingLocale()
    return remember(resources, locale, currency) {
        FieldValueText(resources, viewModel.phones, FormEnvironment(locale, currency), ZoneId.systemDefault())
    }
}

/** Saving or deleting an existing item closes the form; the list shows the change. */
@Composable
private fun Messages(
    viewModel: CaptureViewModel,
    snackbar: SnackbarHostState,
    navigation: SectionNavigation,
    onSavedAndClosed: () -> Unit
) {
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                CaptureEvent.SAVED -> snackbar.showSnackbar(resources.getString(R.string.capture_saved))
                CaptureEvent.SAVE_FAILED -> snackbar.showSnackbar(resources.getString(R.string.capture_save_failed))
                CaptureEvent.STORAGE_FULL -> snackbar.showSnackbar(resources.getString(R.string.errors_storage_full))
                CaptureEvent.DELETE_FAILED -> snackbar.showSnackbar(resources.getString(R.string.records_delete_failed))
                CaptureEvent.SAVED_AND_CLOSED -> onSavedAndClosed()
                CaptureEvent.DELETED -> navigation.onBack()
            }
        }
    }
}
