package com.businessdatamanager.core.ui.form

import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.RecordValues

/**
 * The state a generated form shows. [errors] holds only the errors to show: those of fields the user has left, or all
 * of them after a save attempt (`claude/features/capture.md`, *Manual input*). [values] are the readable canonical
 * values, needed for a currency taken from another field.
 */
data class FormUiState(
    val inputs: Map<FieldId, FieldInput>,
    val errors: Map<FieldId, FormError>,
    val values: RecordValues
)
