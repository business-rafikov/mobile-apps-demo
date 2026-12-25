package com.businessdatamanager.feature.contacts.group

import com.businessdatamanager.core.data.GroupType

/** What the group form's controls call. */
internal class GroupFormActions(
    val onNameChange: (String) -> Unit,
    val onNameBlur: () -> Unit,
    val onTypeChange: (GroupType) -> Unit,
    val onSave: () -> Unit,
    val onDelete: (() -> Unit)?,
    val onCancelDelete: () -> Unit,
    val onConfirmDelete: () -> Unit
)
