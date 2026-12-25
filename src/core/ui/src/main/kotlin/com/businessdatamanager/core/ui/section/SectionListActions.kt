package com.businessdatamanager.core.ui.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration

/**
 * The controls at the top of a section list (`claude/main/ui.md`, *Section lists*): Filter, which shows the text
 * filter field while it is on or has text, Export and Add new.
 *
 * @param onExport exports what the list shows; `null` hides the button
 * @param canExport the list shows at least one record
 */
@Composable
fun SectionListActions(
    filterOpen: Boolean,
    filter: String,
    onFilterOpenChange: (Boolean) -> Unit,
    onFilterChange: (String) -> Unit,
    onAddNew: () -> Unit,
    onExport: (() -> Unit)? = null,
    canExport: Boolean = true
) {
    val showFilter = filterOpen || filter.isNotEmpty()
    SectionActionRow(
        filterSelected = showFilter,
        onFilter = { onFilterOpenChange(!showFilter) },
        onAddNew = onAddNew,
        onExport = onExport,
        canExport = canExport
    )
    if (showFilter) {
        OutlinedTextField(
            value = filter,
            onValueChange = onFilterChange,
            label = { Text(stringResource(R.string.common_search_label)) },
            leadingIcon = { IllustratedIcon(Illustration.SEARCH, contentDescription = null, size = 18.dp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
    }
}

/** Filter, Export and Add new; they wrap when a language or a large font needs more room. */
@Composable
fun SectionActionRow(
    filterSelected: Boolean,
    onFilter: () -> Unit,
    onAddNew: () -> Unit,
    onExport: (() -> Unit)? = null,
    canExport: Boolean = true
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = filterSelected,
            onClick = onFilter,
            label = { Text(stringResource(R.string.common_action_filter)) },
            leadingIcon = { IllustratedIcon(Illustration.FILTER, contentDescription = null, size = 18.dp) }
        )
        Spacer(Modifier.weight(1f))
        onExport?.let { ExportButton(onClick = it, enabled = canExport) }
        FilledTonalButton(onClick = onAddNew, contentPadding = COMPACT) {
            IllustratedIcon(Illustration.ADD, contentDescription = null, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.common_action_add_new))
        }
    }
}

/** Opens the export of the listed or selected records. */
@Composable
fun ExportButton(onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(onClick = onClick, enabled = enabled, contentPadding = COMPACT) {
        IllustratedIcon(Illustration.EXPORT, contentDescription = null, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.common_action_export))
    }
}

/** The centered message of an empty list, with an optional action (e.g. Clear for a filter that matches nothing). */
@Composable
fun ListMessage(title: String, body: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            body?.let { Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
            action?.let { TextButton(onClick = onAction) { Text(it) } }
        }
    }
}

/** Three buttons fit side by side on a small phone. */
private val COMPACT = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
