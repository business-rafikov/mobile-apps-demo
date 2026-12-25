package com.businessdatamanager.feature.records.list

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.paging.testing.asSnapshot
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.RelatedFilter
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.FilterValue
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordSearch
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeExports
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.feature.records.FakeItemDeleter
import com.businessdatamanager.feature.records.FakeRelatedRecords
import com.businessdatamanager.feature.records.NoSource
import com.businessdatamanager.feature.records.QueryRecordingStore
import com.businessdatamanager.feature.records.TestDomainConfig
import java.time.Duration
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The list controls become the record query (claude/features/records.md, *Search, sort and filters*). */
@RunWith(RobolectricTestRunner::class)
class RecordListViewModelTest {
    private val store = QueryRecordingStore()
    private val related = FakeRelatedRecords()
    private val settings = FakeSettings()
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val deleter = FakeItemDeleter()
    private val diagnostics = FakeDiagnostics()
    private val exports = FakeExports()
    private val export = RecordExport(exports, NoSource, store, TestDomainConfig())

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) =
        RecordListViewModel(TestDomainConfig(), store, related, phones, settings, deleter, export, diagnostics, saved)
            .also { it.setLocale(Locale.GERMANY) }

    @Test
    fun exportTakesTheShownItemsOrOnlyTheSelectedOnes() = runBlocking {
        val vm = viewModel()
        vm.onSearchChange("sample")
        val pages = vm.pages.launchIn(CoroutineScope(Dispatchers.Main))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        vm.export(7)
        assertEquals(ListEvent.EXPORT_READY, vm.events.first())
        assertEquals("sample", (exports.request?.selection as RecordSelection.Filtered).query.search?.text)
        assertEquals(1, exports.request?.count)

        val ids = setOf(RecordId.random(), RecordId.random())
        ids.forEach { vm.selection.toggle(it.value) }
        vm.export(7)
        assertEquals(RecordSelection.Ids(ids), exports.request?.selection)
        assertEquals(2, exports.request?.count)
        pages.cancel()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun aLongPressStartsSelectionAndTapsChangeIt() {
        val vm = viewModel()
        vm.selection.toggle("a")
        vm.selection.toggle("b")
        vm.selection.toggle("a")

        assertEquals(setOf("b"), vm.selection.state.value.ids)
        vm.selection.clear()
        assertFalse(vm.selection.state.value.active)
    }

    @Test
    fun selectAllTakesEveryRecordOfTheShownQuery() {
        val vm = viewModel()
        loadedQuery(vm)
        vm.selection.toggle("a")

        vm.selectAll()
        idle()

        assertEquals(setOf(store.record.id.value), vm.selection.state.value.ids)
    }

    @Test
    fun deletingAsksFirstAndEndsSelectionMode() {
        val vm = viewModel()
        vm.selection.toggle(store.record.id.value)
        vm.selection.confirmDelete()
        idle()
        assertTrue(deleter.deleted.isEmpty())

        vm.selection.requestDelete()
        vm.selection.confirmDelete()
        idle()

        assertEquals(listOf(setOf(store.record.id)), deleter.deleted)
        assertFalse(vm.selection.state.value.active)
    }

    @Test
    fun aFailedDeleteKeepsTheSelectionAndIsReported() {
        val vm = viewModel()
        val events = mutableListOf<ListEvent>()
        val collector = MainScope().launch { vm.events.collect { events += it } }
        deleter.failing = true
        val id = RecordId.random().value
        vm.selection.toggle(id)

        vm.selection.requestDelete()
        vm.selection.confirmDelete()
        idle()

        assertEquals(setOf(id), vm.selection.state.value.ids)
        assertFalse(vm.selection.state.value.confirming)
        assertEquals(listOf(ListEvent.DELETE_FAILED), events)
        assertEquals(listOf("records.delete_failed"), diagnostics.codes)
        collector.cancel()
    }

    @Test
    fun theSelectionSurvivesProcessDeath() {
        val saved = SavedStateHandle()
        viewModel(saved).selection.toggle("a")

        assertEquals(setOf("a"), viewModel(saved).selection.state.value.ids)
    }

    /** Loads the first page with the query in effect after the search delay; @return that query. */
    private fun loadedQuery(vm: RecordListViewModel): RecordQuery {
        MainScope().launch { vm.pages.asSnapshot() }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(RecordListViewModel.SEARCH_DELAY_MS + 100))
        return store.queries.last()
    }

    @Test
    fun startsWithTheDefaultQueryInTheFormattingLocale() {
        assertEquals(RecordQuery(locale = Locale.GERMANY), loadedQuery(viewModel()))
    }

    @Test
    fun relatedRecordsRestrictTheQueryUntilCleared() {
        val vm = viewModel()
        vm.onRelatedChange(RelatedFilter(contacts = setOf("c1")))
        assertTrue(vm.controls.value.isNarrowed)
        assertEquals(RecordQuery(ids = setOf(related.linked), locale = Locale.GERMANY), loadedQuery(vm))

        vm.clearSearchAndFilters()
        assertEquals(RecordQuery(locale = Locale.GERMANY), loadedQuery(vm))
    }

    @Test
    fun theFilterFormSurvivesProcessDeath() {
        val saved = SavedStateHandle()
        val filter = RelatedFilter(setOf("c1"), setOf("k1"), setOf(TaskType.ISSUE))
        viewModel(saved).onRelatedChange(filter)

        assertEquals(filter, viewModel(saved).controls.value.related)
    }

    @Test
    fun aDeletedContactLeavesTheFilter() {
        val vm = viewModel()
        vm.onRelatedChange(RelatedFilter(contacts = setOf("c1", "c2"), categories = setOf("k1")))
        related.contactList.value = related.contactList.value.drop(1)
        related.categoryList.value = emptyList()
        idle()

        assertEquals(RelatedFilter(contacts = setOf("c2")), vm.controls.value.related)
    }

    @Test
    fun sortFilterAndSearchBecomeTheQuery() {
        val vm = viewModel()
        vm.onSortChange("title")
        vm.onFilterChange("flag", FilterChoice.NotSet)
        vm.onSearchChange("café")

        assertEquals(
            RecordQuery(
                sortId = "title",
                filters = mapOf("flag" to FilterValue.NotSet),
                search = RecordSearch("café", foldDiacritics = true),
                locale = Locale.GERMANY
            ),
            loadedQuery(vm)
        )
    }

    @Test
    fun diacriticSettingAndClearingAreApplied() {
        settings.diacriticInsensitiveSearch.value = false
        val vm = viewModel()
        vm.onFilterChange("flag", FilterChoice.Bool(true))
        vm.onSearchChange("x")
        assertEquals(RecordSearch("x", foldDiacritics = false), loadedQuery(vm).search)
        assertEquals(mapOf("flag" to FilterValue.Equals(FieldValue.Bool(true))), store.queries.last().filters)

        vm.clearSearchAndFilters()
        assertEquals(RecordQuery(locale = Locale.GERMANY), loadedQuery(vm))
    }

    @Test
    fun controlsSurviveProcessDeath() {
        val saved = SavedStateHandle()
        val first = viewModel(saved)
        first.onSortChange("title")
        first.onFilterChange("flag", FilterChoice.Bool(false))
        first.onSearchChange("abc")

        assertEquals(first.controls.value, viewModel(saved).controls.value)
    }
}
