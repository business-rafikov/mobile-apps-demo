package com.businessdatamanager.core.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** The [actions] of a selection list below its search field; nothing when there are none. */
@Composable
fun SelectionActionButtons(actions: List<SelectionAction>, query: String, onClosed: () -> Unit) {
    if (actions.isEmpty()) return
    Column {
        actions.forEach { action ->
            TextButton(onClick = {
                onClosed()
                action.onClick(query.trim())
            }) { Text(action.text) }
        }
    }
}
