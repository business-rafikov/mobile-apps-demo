package com.businessdatamanager.feature.locations.form

import androidx.compose.runtime.Composable
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.ui.form.FormReader

/** What the location form shows besides its entries; the choices are labelled with their sections' names. */
internal class LocationFormContent(
    val reader: FormReader,
    val contacts: RelatedChoice,
    val tasks: RelatedChoice,
    val categories: RelatedChoice,
    val media: FormMedia,
    val coordinates: CoordinatesControl,
    /** Opens the contact form from the contact list. */
    val createContact: CreateContact,
    /** The control of the related items. */
    val items: @Composable (enabled: Boolean) -> Unit
)
