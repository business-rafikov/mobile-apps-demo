package com.businessdatamanager.feature.tasks.form

import androidx.compose.runtime.Composable
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.ui.form.FormReader
import java.util.Currency

/** What the task form shows besides its entries. */
internal class TaskFormContent(
    val reader: FormReader,
    val currency: Currency?,
    /** The contacts to choose from, labelled with the Contacts section's name. */
    val contacts: RelatedChoice,
    val media: FormMedia,
    /** Opens the contact form from a contact list: the asking list's name, and whether it holds one contact. */
    val createContact: (list: String, single: Boolean) -> CreateContact,
    /** The control of the related items. */
    val items: @Composable (enabled: Boolean) -> Unit
)
