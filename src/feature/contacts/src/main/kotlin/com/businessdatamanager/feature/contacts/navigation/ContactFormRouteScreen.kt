package com.businessdatamanager.feature.contacts.navigation

import android.content.ActivityNotFoundException
import android.icu.text.Collator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.contacts.contact.ContactFormActions
import com.businessdatamanager.feature.contacts.contact.ContactFormContent
import com.businessdatamanager.feature.contacts.contact.ContactFormEvent
import com.businessdatamanager.feature.contacts.contact.ContactFormScreen
import com.businessdatamanager.feature.contacts.contact.ContactFormViewModel
import com.businessdatamanager.feature.contacts.contact.PickPhoneContact
import com.businessdatamanager.feature.contacts.contact.PickedContact
import com.businessdatamanager.feature.contacts.contact.ltr
import com.businessdatamanager.feature.contacts.contact.readPickedContact
import kotlinx.coroutines.launch

/**
 * The contact form with its messages, the system contacts picker and the question whether to open a contact the
 * picked phone contact was copied to before (`claude/features/contacts.md`, *Contact form*).
 */
@Composable
internal fun ContactFormRouteScreen(
    viewModel: ContactFormViewModel,
    groupsLabel: String,
    navigation: ContactsNavigation
) {
    val state by viewModel.state.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val phoneSupport by viewModel.phoneSupport.collectAsState()
    val savedName by viewModel.savedName.collectAsState()
    val locale = formattingLocale()
    val snackbar = remember { SnackbarHostState() }
    var copied by rememberSaveable(stateSaver = COPIED_SAVER) { mutableStateOf(null) }
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    Messages(viewModel, snackbar, navigation) { copied = it }
    val pick = rememberPhoneContactPicker(viewModel, snackbar)
    LaunchedEffect(viewModel) { if (viewModel.consumeOpenPicker()) pick() }
    val search = remember(locale, phoneSupport.foldDiacritics) { TextSearch(locale, phoneSupport.foldDiacritics) }
    ContactFormScreen(
        title = if (state.isNew) stringResource(R.string.contacts_new_title) else savedName.orEmpty(),
        navigation = navigation.section,
        state = state,
        content = ContactFormContent(
            reader = viewModel.reader,
            messengers = viewModel.shownMessengers(state),
            groupsLabel = groupsLabel,
            groups = groups.sortedWith(compareBy(Collator.getInstance(locale)::compare) { it.name })
                .map { group -> SelectionEntry(group.id, group.name) { search.matches(group.name, it) } },
            phoneSupport = phoneSupport,
            phoneText = { ltr(viewModel.phones.formatInternational(it)) }
        ),
        actions = actions(viewModel, pick.takeIf { state.isNew }, existing = !state.isNew),
        snackbar = snackbar
    )
    copied?.let { event ->
        AlreadyCopiedDialog(event, onDismiss = { copied = null }, choose = viewModel.returns) {
            copied = null
            if (viewModel.returns) {
                navigation.returnContact(event.contactId)
                viewModel.discard()
                navigation.section.onBack()
                return@AlreadyCopiedDialog
            }
            navigation.openCopiedContact(event.contactId, event.picked.name, event.picked.phone)
        }
    }
}

/** The question survives rotation and process death. */
internal val COPIED_SAVER = listSaver<ContactFormEvent.AlreadyCopied?, String?>(
    save = { event -> event?.run { listOf(contactId, name, picked.name, picked.phone, picked.key) }.orEmpty() },
    restore = { saved ->
        val (id, name, pickedName) = saved
        val (phone, key) = saved.takeLast(2)
        ContactFormEvent.AlreadyCopied(id.orEmpty(), name.orEmpty(), PickedContact(pickedName.orEmpty(), phone, key))
    }
)

private fun actions(viewModel: ContactFormViewModel, pick: (() -> Unit)?, existing: Boolean) = ContactFormActions(
    onInputChange = viewModel::onInputChange,
    onBlur = viewModel::onBlur,
    onGroupsChange = viewModel::onGroupsChange,
    onAddMessenger = viewModel::addMessenger,
    onRemoveLink = viewModel::removeLink,
    onPickPhoneContact = pick,
    onTakeOver = viewModel::takeOver,
    onResumable = viewModel::onResumable,
    onSave = viewModel::save,
    onDiscard = viewModel::discard,
    onDelete = if (existing) viewModel::requestDelete else null,
    onCancelDelete = viewModel::cancelDelete,
    onConfirmDelete = viewModel::confirmDelete
)

/** Closing the form, short messages, and the already-copied question ([onCopied]). */
@Composable
private fun Messages(
    viewModel: ContactFormViewModel,
    snackbar: SnackbarHostState,
    navigation: ContactsNavigation,
    onCopied: (ContactFormEvent.AlreadyCopied) -> Unit
) {
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is ContactFormEvent.Close -> null.also {
                    event.created?.let(navigation.returnContact)
                    navigation.section.onBack()
                }

                ContactFormEvent.SaveFailed -> R.string.contacts_save_failed

                ContactFormEvent.StorageFull -> R.string.errors_storage_full

                ContactFormEvent.DeleteFailed -> R.string.records_delete_failed

                ContactFormEvent.PickFailed -> R.string.contacts_from_phone_failed

                is ContactFormEvent.AlreadyCopied -> null.also { onCopied(event) }
            }
            message?.let { snackbar.showSnackbar(resources.getString(it)) }
        }
    }
}

/** Opens the system contacts picker; without a contacts app, says that the phone contact cannot be read. */
@Composable
private fun rememberPhoneContactPicker(viewModel: ContactFormViewModel, snackbar: SnackbarHostState): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(PickPhoneContact()) { uri ->
        uri?.let {
            scope.launch { readPickedContact(resolver, it)?.let(viewModel::onPicked) ?: viewModel.onPickFailed() }
        }
    }
    return {
        val isOpened = try {
            picker.launch(Unit)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            // The only contacts app does not let others open it.
            false
        }
        if (!isOpened) {
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.contacts_from_phone_failed)) }
        }
    }
}

@Composable
private fun AlreadyCopiedDialog(
    event: ContactFormEvent.AlreadyCopied,
    onDismiss: () -> Unit,
    choose: Boolean,
    onOpen: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.contacts_already_copied_title)) },
        text = {
            Text(if (choose) event.name else stringResource(R.string.contacts_already_copied_body, event.name))
        },
        confirmButton = {
            val text = if (choose) R.string.contacts_already_copied_choose else R.string.contacts_open
            TextButton(onClick = onOpen) { Text(stringResource(text)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}
