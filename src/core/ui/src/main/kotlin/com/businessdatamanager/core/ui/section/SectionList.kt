package com.businessdatamanager.core.ui.section

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.LoadingState

/**
 * The rows of a [SectionList].
 *
 * @property rows what the filter leaves; `null` while loading
 * @property total the number of records without the filter
 */
class SectionListContent<T>(val rows: List<T>?, val total: Int, val key: (T) -> String)

/** The texts of a [SectionList] that differ between the sections. */
data class SectionListTexts(
    val title: String,
    val emptyTitle: String,
    val noMatch: String,
    val emptyBody: String? = null
)

/** What the controls of a [SectionList] do. */
class SectionListCallbacks(val onFilterChange: (String) -> Unit, val onAddNew: () -> Unit, val onExport: () -> Unit)

/**
 * The list of a section (`claude/main/ui.md`, *Section lists*): Filter, Export and Add new, the name filter, then the
 * rows, or why there are none.
 *
 * @param extraFilter a further filter below the text filter
 * @param noMatchMessage replaces the message shown when the filter matches nothing
 */
@Composable
fun <T> SectionList(
    texts: SectionListTexts,
    navigation: SectionNavigation,
    content: SectionListContent<T>,
    filter: String,
    callbacks: SectionListCallbacks,
    modifier: Modifier = Modifier,
    extraFilter: @Composable () -> Unit = {},
    noMatchMessage: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit
) {
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    val rows = content.rows
    SectionScaffold(title = texts.title, navigation = navigation, modifier = modifier) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SectionListActions(
                filterOpen = filterOpen,
                filter = filter,
                onFilterOpenChange = { filterOpen = it },
                onFilterChange = callbacks.onFilterChange,
                onAddNew = callbacks.onAddNew,
                onExport = callbacks.onExport,
                canExport = !rows.isNullOrEmpty()
            )
            extraFilter()
            when {
                rows == null -> LoadingState()

                content.total == 0 -> ListMessage(texts.emptyTitle, texts.emptyBody)

                rows.isEmpty() -> noMatchMessage?.invoke() ?: ListMessage(
                    texts.noMatch,
                    // Without a text, another filter of the section leaves no row.
                    action = if (filter.isEmpty()) null else stringResource(R.string.form_action_clear),
                    onAction = { callbacks.onFilterChange("") }
                )

                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(rows, key = content.key) {
                        row(it)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
