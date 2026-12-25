package com.businessdatamanager.core.forms

import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.ui.form.FieldInput

/** What the controls of a [RecordFormScreen] call. */
class RecordFormActions(
    val onInputChange: (FieldId, FieldInput) -> Unit,
    val onBlur: (FieldId) -> Unit,
    val onListChange: (String, Collection<String>) -> Unit,
    val onResumable: (Boolean) -> Unit,
    val onSave: () -> Unit,
    val onDiscard: () -> Unit,
    val onDelete: () -> Unit,
    val onCancelDelete: () -> Unit,
    val onConfirmDelete: () -> Unit
)

fun RecordFormViewModel.actions() = RecordFormActions(
    onInputChange = ::onInputChange,
    onBlur = ::onBlur,
    onListChange = ::onListChange,
    onResumable = ::onResumable,
    onSave = ::save,
    onDiscard = ::discard,
    onDelete = ::requestDelete,
    onCancelDelete = ::cancelDelete,
    onConfirmDelete = ::confirmDelete
)
