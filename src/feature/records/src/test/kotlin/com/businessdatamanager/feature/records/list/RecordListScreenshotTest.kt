package com.businessdatamanager.feature.records.list

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.RelatedFilter
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.FilterDefinition
import com.businessdatamanager.core.model.domain.SortOption
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.core.ui.section.SectionNavigation
import java.math.BigDecimal
import java.time.Instant
import java.util.Currency
import kotlinx.coroutines.flow.flowOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The record list with records, empty, in dark, RTL and at the largest font scale (claude/dev/testing.md). Labels reuse
 * common strings; the sample values are generated.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class RecordListScreenshotTest {
    private val capture = ScreenCapture("records_list_")

    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())

    @Test
    fun records() = capture("records") { Screen(RECORDS) }

    @Test
    fun recordsDark() = capture("records_dark", night = true) { Screen(RECORDS) }

    @Test
    fun recordsRtl() = capture("records_rtl", rtl = true) { Screen(RECORDS) }

    @Test
    fun recordsLargestFont() = capture("records_font_2x", fontScale = 2f) { Screen(RECORDS) }

    @Test
    fun recordsLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("records_$tag", rtl = tag == "ar") { Screen(RECORDS) }
    }

    @Test
    fun empty() = capture("empty") { Screen(emptyList()) }

    @Test
    fun narrowed() = capture("narrowed") { Screen(RECORDS.take(1), NARROWED) }

    @Test
    fun noMatch() = capture("no_match") { Screen(emptyList(), NARROWED) }

    @Test
    fun withoutControls() = capture("without_controls") { Screen(RECORDS, options = NO_OPTIONS) }

    @Test
    fun selection() = capture("selection") {
        Screen(RECORDS, selection = SelectionState(ids = RECORDS.take(2).map { it.id.value }.toSet()))
    }

    @Test
    fun deleteSelected() = capture("delete_selected") {
        Screen(RECORDS, selection = SelectionState(ids = setOf(RECORDS.first().id.value), confirming = true))
    }

    @Test
    fun filterForm() = capture("filter_form") { FilterForm() }

    @Test
    fun filterFormRtlLargestFont() = capture("filter_form_rtl_font_2x", rtl = true, fontScale = 2f) { FilterForm() }

    @Composable
    private fun FilterForm() = ItemFilterForm(
        choices = FilterFormChoices(
            contacts = choice(
                R.string.home_section_contacts,
                R.string.contacts_item_none,
                R.string.contacts_item_choose
            ),
            categories =
                choice(
                    R.string.home_section_categories,
                    R.string.categories_item_none,
                    R.string.categories_item_choose
                ),
            locations =
                choice(R.string.home_section_locations, R.string.form_value_not_set, R.string.locations_item_choose)
        ),
        applied = RelatedFilter(contacts = setOf("1"), taskTypes = setOf(TaskType.ISSUE)),
        onApply = {},
        onClose = {},
        onHome = {}
    )

    @Composable
    private fun choice(label: Int, none: Int, choose: Int) =
        RelatedChoice(stringResource(label), listOf(SelectionEntry("1", "Anna Example") { true }), none, choose)

    @Composable
    private fun Screen(
        records: List<Record>,
        controls: ListControls = ListControls(),
        options: ListOptions = OPTIONS,
        selection: SelectionState = SelectionState()
    ) {
        val loaded = LoadStates(
            refresh = LoadState.NotLoading(endOfPaginationReached = true),
            prepend = LoadState.NotLoading(endOfPaginationReached = true),
            append = LoadState.NotLoading(endOfPaginationReached = true)
        )
        RecordListScreen(
            title = stringResource(R.string.home_section_items),
            navigation = SectionNavigation(onBack = {}, onHome = {}),
            records = flowOf(PagingData.from(records, loaded)).collectAsLazyPagingItems(),
            listFields = FIELDS,
            options = options,
            controls = controls,
            actions = ListActions({}, {}, { _, _ -> }, {}),
            onClearSearchAndFilters = {},
            phones = phones,
            currency = Currency.getInstance("EUR"),
            onAddNew = {},
            onExport = {},
            onOpen = {},
            selection = selection,
            selectionActions = SelectionActions({}, {}, {}, {}, {}, {})
        )
    }

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val TITLE = FieldId("title")
        val FLAG = FieldId("flag")
        val PRICE = FieldId("price")
        val FIELDS = listOf(
            FieldDefinition(TITLE, TextRes(R.string.home_section_items), FieldType.TEXT, required = true),
            FieldDefinition(FLAG, TextRes(R.string.form_boolean_yes), FieldType.BOOLEAN),
            FieldDefinition(PRICE, TextRes(R.string.form_currency_title), FieldType.MONEY)
        )
        val OPTIONS = ListOptions(
            hasSearch = true,
            sortOptions = listOf(
                SortOption("newest", TextRes(R.string.home_section_items), null, true),
                SortOption("title", TextRes(R.string.form_currency_title), TITLE, false)
            ),
            filters = listOf(FilterDefinition("flag", FIELDS[1].label, FLAG) to FIELDS[1])
        )
        val NO_OPTIONS = ListOptions(hasSearch = false, sortOptions = emptyList(), filters = emptyList())
        val NARROWED =
            ListControls(search = "delivery", sortId = "title", filters = mapOf("flag" to FilterChoice.Bool(true)))
        val RECORDS = listOf(
            record("Delivery to the north warehouse", FieldValue.Bool(true), "1250.00"),
            record("Quarterly inventory check of every shelf in the main hall", FieldValue.Bool(false), "89.90"),
            record("Short", null, null)
        )

        fun record(title: String, flag: FieldValue?, price: String?) = Record(
            RecordId.random(),
            listOfNotNull(
                TITLE to FieldValue.Text.of(title),
                flag?.let { FLAG to it },
                price?.let { PRICE to FieldValue.Decimal(BigDecimal(it)) }
            ).toMap(),
            Instant.EPOCH,
            Instant.EPOCH
        )
    }
}
