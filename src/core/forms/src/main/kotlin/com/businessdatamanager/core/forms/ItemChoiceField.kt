package com.businessdatamanager.core.forms

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.ui.component.NextPageLoading
import com.businessdatamanager.core.ui.component.NothingFound
import com.businessdatamanager.core.ui.component.SelectionCheckRow
import com.businessdatamanager.core.ui.component.SelectionDialog
import com.businessdatamanager.core.ui.component.SelectionSearch
import com.businessdatamanager.core.ui.display.FieldValueText
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.locale.formattingLocale
import java.time.ZoneId
import kotlinx.coroutines.delay

/** The related items by name, and the button that opens the searchable, paged list with check boxes. */
@Composable
fun ItemChoiceField(choice: ItemChoice, selected: Set<String>, enabled: Boolean, onChange: (Set<String>) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val title = itemTitle(choice)
    val records by produceState(emptyList<Record>(), selected) { value = choice.picker.load(selected) }
    RelatedItems(choice.label, records.map(title), enabled) { choosing = true }
    if (choosing) {
        val locale = formattingLocale()
        var query by rememberSaveable { mutableStateOf("") }
        var searched by rememberSaveable { mutableStateOf("") }
        LaunchedEffect(query) {
            if (query.isNotEmpty()) delay(SEARCH_DELAY_MS)
            searched = query
        }
        val pages = remember(searched, choice.foldDiacritics, locale) {
            choice.picker.pages(searched, choice.foldDiacritics, locale)
        }
        ItemChoiceDialog(
            label = choice.label,
            search = if (choice.picker.hasSearch) query else null,
            onSearchChange = { query = it },
            items = pages.collectAsLazyPagingItems(),
            title = title,
            selected = selected,
            onDone = {
                choosing = false
                onChange(it)
            },
            onDismiss = { choosing = false }
        )
    }
}

/** The names of the related items and Choose; stateless part of [ItemChoiceField]. */
@Composable
fun RelatedItems(label: String, names: List<String>, enabled: Boolean, onChoose: () -> Unit) {
    LabeledGroup(label, error = null) {
        Text(names.joinToString(", ").ifEmpty { stringResource(R.string.records_item_none) })
        OutlinedButton(onClick = onChoose, enabled = enabled) { Text(stringResource(R.string.records_item_choose)) }
    }
}

@Composable
private fun itemTitle(choice: ItemChoice): (Record) -> String {
    val resources = LocalResources.current
    val locale = formattingLocale()
    return remember(resources, locale, choice.currency) {
        val text = FieldValueText(
            resources,
            choice.phones,
            FormEnvironment(locale, choice.currency),
            ZoneId.systemDefault()
        )
        val field = choice.picker.titleField
        val title: (Record) -> String = { record ->
            field?.let { record.values[it.id]?.let { value -> text.format(it, value, record.values) } } ?: text.notSet()
        }
        title
    }
}

@Composable
internal fun ItemChoiceDialog(
    label: String,
    search: String?,
    onSearchChange: (String) -> Unit,
    items: LazyPagingItems<Record>,
    title: (Record) -> String,
    selected: Set<String>,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var checked by rememberSaveable { mutableStateOf(ArrayList(selected)) }
    SelectionDialog(title = label, onDone = { onDone(checked.toSet()) }, onDismiss = onDismiss) {
        search?.let { item { SelectionSearch(it, onSearchChange) } }
        items(count = items.itemCount, key = items.itemKey { it.id.value }) { index ->
            items[index]?.let { record ->
                val id = record.id.value
                SelectionCheckRow(title(record), id in checked) { on ->
                    checked = ArrayList(if (on) checked + id else checked - id)
                }
            }
        }
        item { ListEnd(items) }
    }
}

/** The loading, failed and nothing-found states below the loaded items. */
@Composable
private fun ListEnd(items: LazyPagingItems<Record>) {
    val states = listOf(items.loadState.refresh, items.loadState.append)
    when {
        states.any { it is LoadState.Loading } -> NextPageLoading(modifier = Modifier.fillMaxWidth())

        states.any { it is LoadState.Error } -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.records_load_failed), modifier = Modifier.weight(1f))
            TextButton(onClick = items::retry) { Text(stringResource(R.string.common_action_retry)) }
        }

        items.itemCount == 0 -> NothingFound()
    }
}

/** Quiet time after typing before the search runs. */
private const val SEARCH_DELAY_MS = 300L
