package com.businessdatamanager.core.ui.section

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.LoadingState

/**
 * What a [SectionForm] shows and guards.
 *
 * @property missing the edited record does not exist (any more)
 * @property dirty there are unsaved changes, so Back and Home ask first
 */
data class SectionFormStatus(val loading: Boolean, val missing: Boolean, val saving: Boolean, val dirty: Boolean)

/** The texts of a [SectionForm] that differ between the sections. */
data class SectionFormTexts(val title: String, val missing: String, val unsaved: String)

/**
 * The frame of an update form (`claude/main/ui.md`, *Section lists*): loading, a record that is gone, or the
 * scrolling [body]. Back and Home with unsaved changes ask before discarding them.
 *
 * @param onDiscard runs before the form is left without saving
 */
@Composable
fun SectionForm(
    texts: SectionFormTexts,
    navigation: SectionNavigation,
    status: SectionFormStatus,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null,
    onDiscard: () -> Unit = {},
    body: @Composable ColumnScope.() -> Unit
) {
    // Where the user wants to go while the question is open: `true` = Home, `false` = Back.
    var leaving by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val guarded = status.dirty && !status.saving
    val leave = { home: Boolean -> if (guarded) leaving = home else navigation.leave(home) }
    BackHandler(enabled = guarded) { leaving = false }
    SectionScaffold(
        title = texts.title,
        navigation = SectionNavigation(onBack = { leave(false) }, onHome = { leave(true) }),
        modifier = modifier.fillMaxSize(),
        snackbar = snackbar
    ) { padding ->
        when {
            status.missing -> Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), Alignment.Center) {
                Text(texts.missing, textAlign = TextAlign.Center)
            }

            status.loading -> LoadingState(Modifier.padding(padding))

            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = body
            )
        }
    }
    leaving?.let { home ->
        DiscardDialog(
            text = texts.unsaved,
            onDiscard = {
                leaving = null
                onDiscard()
                navigation.leave(home)
            },
            onKeep = { leaving = null }
        )
    }
}

/** Asks before unsaved entries are thrown away. */
@Composable
fun DiscardDialog(text: String, onDiscard: () -> Unit, onKeep: () -> Unit) = AlertDialog(
    onDismissRequest = onKeep,
    title = { Text(stringResource(R.string.capture_unsaved_title)) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.capture_unsaved_discard)) } },
    dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.capture_unsaved_keep)) } }
)

private fun SectionNavigation.leave(home: Boolean) = if (home) onHome() else onBack()
