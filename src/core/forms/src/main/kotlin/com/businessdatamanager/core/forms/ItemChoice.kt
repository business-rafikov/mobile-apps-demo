package com.businessdatamanager.core.forms

import com.businessdatamanager.core.model.field.PhoneNumbers
import java.util.Currency

/** What an [ItemChoiceField] needs to show and search items. */
class ItemChoice(
    /** The displayed name of the Items section. */
    val label: String,
    val picker: ItemPicker,
    val phones: PhoneNumbers,
    val currency: Currency?,
    val foldDiacritics: Boolean
)
