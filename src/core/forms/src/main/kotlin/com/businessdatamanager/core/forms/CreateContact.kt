package com.businessdatamanager.core.forms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.SelectionAction

/**
 * Creating a contact from a contact selection list (`claude/features/capture.md`, *Selecting related records*): opens
 * the contact form with [name] filled in, or, with [fromPhone], with the system contacts picker open.
 */
fun interface CreateContact {
    fun open(name: String, fromPhone: Boolean)
}

/** The actions of a contact selection list. */
@Composable
fun contactActions(create: CreateContact): List<SelectionAction> = listOf(
    SelectionAction(stringResource(R.string.contacts_new_title)) { name ->
        create.open(name, fromPhone = false)
    },
    SelectionAction(stringResource(R.string.contacts_from_phone)) {
        create.open("", fromPhone = true)
    }
)

/** Hands the contact saved in the contact form to the form it was opened from. */
fun NavController.returnContact(contactId: String) {
    previousBackStackEntry?.savedStateHandle?.set(KEY_CONTACT, contactId)
}

/** Calls [onContact] once with a contact saved in the contact form that was opened from this screen. */
@Composable
fun ReturnedContact(entry: NavBackStackEntry, onContact: (String) -> Unit) {
    val contact by entry.savedStateHandle.getStateFlow<String?>(KEY_CONTACT, null).collectAsState()
    LaunchedEffect(contact) {
        contact?.let {
            entry.savedStateHandle[KEY_CONTACT] = null
            onContact(it)
        }
    }
}

private const val KEY_CONTACT = "result.contact"
