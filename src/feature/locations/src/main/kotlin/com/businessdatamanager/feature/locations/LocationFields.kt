package com.businessdatamanager.feature.locations

import com.businessdatamanager.core.data.CommonLimits
import com.businessdatamanager.core.forms.RecordFormFields
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.text.TextRes

/** The location form's generated field and its named lists (`claude/features/locations.md`, *Location form*). */
internal object LocationFields {
    private val NAME = FieldId("name")

    /** Lists of the form besides its field; [COORDINATES] holds encoded coordinates, the others IDs. */
    const val COORDINATES = "coordinates"
    const val CONTACTS = "contacts"
    const val TASKS = "tasks"
    const val CATEGORIES = "categories"
    const val ITEMS = "items"

    val form = RecordFormFields(
        listOf(
            FieldDefinition(
                id = NAME,
                label = TextRes(R.string.categories_name_label),
                type = FieldType.TEXT,
                required = true,
                constraints = FieldConstraints(maxLength = CommonLimits.NAME)
            )
        )
    )

    fun values(name: String): RecordValues = mapOf(NAME to FieldValue.Text.of(name))

    fun name(values: RecordValues): String = (values[NAME] as FieldValue.Text).value.trim()
}
