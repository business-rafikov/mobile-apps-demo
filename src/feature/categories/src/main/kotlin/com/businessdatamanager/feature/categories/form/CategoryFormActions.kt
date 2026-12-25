package com.businessdatamanager.feature.categories.form

/** What the category form's controls call. */
internal class CategoryFormActions(
    val onNameChange: (String) -> Unit,
    val onNameBlur: () -> Unit,
    val onParentChange: (String?) -> Unit,
    val onSave: () -> Unit,
    val onDelete: (() -> Unit)?,
    val onCancelDelete: () -> Unit,
    val onConfirmDelete: () -> Unit
)
