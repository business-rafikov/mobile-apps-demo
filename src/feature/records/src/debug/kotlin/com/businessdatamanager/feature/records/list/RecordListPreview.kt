package com.businessdatamanager.feature.records.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import java.time.Instant
import kotlinx.coroutines.flow.flowOf

@ScreenPreviews
@Composable
internal fun RecordListPreview() = BusinessDataManagerTheme {
    val field = FieldDefinition(FieldId("title"), TextRes(R.string.home_section_items), FieldType.TEXT)
    val record =
        Record(RecordId.random(), mapOf(field.id to FieldValue.Text.of("Delivery 12")), Instant.EPOCH, Instant.EPOCH)
    val context = LocalContext.current
    val pages = remember { flowOf(PagingData.from(listOf(record))) }
    RecordListScreen(
        title = stringResource(R.string.home_section_items),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        records = pages.collectAsLazyPagingItems(),
        listFields = listOf(field),
        options = ListOptions(hasSearch = true, sortOptions = emptyList(), filters = emptyList()),
        controls = ListControls(),
        actions = ListActions({}, {}, { _, _ -> }, {}),
        onClearSearchAndFilters = {},
        phones = remember { LibPhoneNumbers.create(context) },
        currency = null,
        onAddNew = {},
        onExport = {},
        onOpen = {},
        selection = SelectionState(),
        selectionActions = SelectionActions({}, {}, {}, {}, {}, {})
    )
}
