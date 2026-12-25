package com.businessdatamanager.feature.settings.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold

/**
 * Settings → About → Open-source licenses: every library and asset of the app, then the trademark notices.
 *
 * @param items `null` while they load
 */
@Composable
internal fun LicencesScreen(items: List<LicensedItem>?, navigation: SectionNavigation, onOpen: (LicensedItem) -> Unit) =
    SectionScaffold(stringResource(R.string.about_licences), navigation) { padding ->
        if (items == null) {
            LoadingState(Modifier.padding(padding))
            return@SectionScaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(items, key = { it.id }) { item ->
                ListItem(
                    headlineContent = { Text(item.name) },
                    supportingContent = {
                        Text(listOfNotNull(item.version, item.licenceNames.ifEmpty { null }).joinToString(" · "))
                    },
                    modifier = Modifier.clickable(role = Role.Button) { onOpen(item) }
                )
            }
            item {
                HorizontalDivider()
                Text(
                    stringResource(R.string.about_trademark_qr),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

/** One library or asset with its licences: the full text, or a link that opens outside the app. */
@Composable
internal fun LicenceScreen(
    item: LicensedItem,
    navigation: SectionNavigation,
    snackbar: SnackbarHostState,
    onOpenLink: (String) -> Unit
) = SectionScaffold(item.name, navigation, snackbar = snackbar) { padding ->
    // Names, links and licence texts are English, whatever the app language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(listOfNotNull(item.id, item.version).joinToString(" "), style = MaterialTheme.typography.bodyMedium)
            item.website?.let { Link(it, onOpenLink) }
            item.licences.forEach { licence ->
                HorizontalDivider()
                if (licence.name.isNotBlank()) {
                    Text(
                        licence.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                licence.url?.let { Link(it, onOpenLink) }
                licence.text?.let {
                    SelectionContainer { Text(it.trim('\n'), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun Link(url: String, onOpenLink: (String) -> Unit) = TextButton(onClick = { onOpenLink(url) }) { Text(url) }
