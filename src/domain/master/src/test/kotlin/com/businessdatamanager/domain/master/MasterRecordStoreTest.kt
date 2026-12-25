package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.FilterValue
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordSearch
import com.businessdatamanager.domain.master.TestStore.Companion.T0
import com.businessdatamanager.domain.master.TestStore.Companion.fullItem
import com.businessdatamanager.domain.master.TestStore.Companion.item
import java.math.BigDecimal
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MasterRecordStoreTest {
    private val test = TestStore()
    private val store = test.store

    @After
    fun tearDown() = test.close()

    @Test
    fun savesAndLoadsEveryFieldType() = runBlocking {
        val record = fullItem()
        store.save(record)
        assertEquals(record, store.load(record.id))
    }

    @Test
    fun saveReplacesAnExistingItem() = runBlocking {
        val record = fullItem()
        store.save(record)
        val changed = record.copy(
            values = record.values - MasterFields.DESCRIPTION + (MasterFields.ENABLED to FieldValue.Bool(true)),
            updatedAt = record.updatedAt.plusSeconds(1)
        )
        store.save(changed)
        assertEquals(changed, store.load(record.id))
        assertEquals(1, store.count(RecordQuery()))
    }

    @Test
    fun rejectsRecordsThatBreakTheFieldRules() = runBlocking {
        val base = item()
        val invalid = listOf(
            base.copy(values = emptyMap()),
            base.with(MasterFields.TITLE, FieldValue.Text.of("x".repeat(121))),
            base.with(MasterFields.RATE, FieldValue.Decimal(BigDecimal("100.01"))),
            base.with(MasterFields.RATE, FieldValue.Decimal(BigDecimal("1.005"))),
            base.with(MasterFields.PHONE, FieldValue.Phone("030 123456")),
            base.with(MasterFields.ENABLED, FieldValue.Text.of("yes")),
            base.with(MasterFields.PHOTOS, FieldValue.Text.of("photo"))
        )
        invalid.forEach { record ->
            assertThrows(IllegalArgumentException::class.java) { runBlocking { store.save(record) } }
        }
        assertEquals(0, store.count(RecordQuery()))
    }

    @Test
    fun pagesNewestFirstWithoutGapsOrDuplicates() = runBlocking {
        // Several items share a creation time, so the id breaks ties.
        val records = (0 until 7).map { item(createdAt = T0.plusSeconds(it / 2L)) }
        records.forEach { store.save(it) }
        val expected = records.sortedWith(compareByDescending<Record> { it.createdAt }.thenByDescending { it.id.value })

        val seen = mutableListOf<Record>()
        var key: PageKey? = null
        do {
            val page = store.loadPage(RecordQuery(), key, limit = 3)
            seen += page.items
            key = page.next
        } while (key != null)

        assertEquals(expected, seen)
    }

    @Test
    fun pagesOldestFirstAndByTitleWithoutGapsOrDuplicates() = runBlocking {
        val titles = listOf("beta", "Alpha", "alpha", "Gamma", "delta", "Beta", "epsilon")
        val records = titles.mapIndexed { i, title -> item(createdAt = T0.plusSeconds(i / 2L), title = title) }
        records.forEach { store.save(it) }

        val oldest = records.sortedWith(compareBy<Record> { it.createdAt }.thenBy { it.id.value })
        assertEquals(oldest, allPages(RecordQuery(sortId = "oldest")))
        val byTitle = allPages(RecordQuery(sortId = "title", locale = Locale.ENGLISH)).map { it.title() }
        assertEquals(listOf("alpha", "Alpha", "beta", "Beta", "delta", "epsilon", "Gamma"), byTitle)
    }

    /** Fast lists with many records (claude/main/robustness.md, *Performance*). */
    @Test
    fun everyPageIsReadFromAnIndexWithoutSorting() = runBlocking {
        val item = fullItem()
        store.save(item)
        val filters = listOf(emptyMap(), mapOf("enabled" to FilterValue.Equals(FieldValue.Bool(false))))
        MasterSort.entries.forEach { sort ->
            filters.forEach { filter ->
                val query = RecordQuery(sort.id, filter)
                val next = MasterListQuery(query).keyOf(checkNotNull(test.database.items().load(item.id.value)))
                val page = MasterListQuery(query).page(next, limit = 50)
                val args = Array(page.argCount) { "0" }
                val plan = test.database.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN ${page.sql}", args).use {
                    generateSequence { if (it.moveToNext()) it.getString(it.getColumnIndexOrThrow("detail")) else null }
                        .toList()
                }
                assertTrue("$sort $filter: $plan", SEARCH.containsMatchIn(plan.single()))
            }
        }
    }

    @Test
    fun titleOrderFollowsTheQueryLocaleAndRebuildsItsKeys() = runBlocking {
        listOf("Zebra", "\u00C4pfel", "Apfel").forEach { store.save(item(title = it)) }

        // German sorts Ä with A, Swedish after Z; the keys are rebuilt for the new locale before the page loads.
        val german = allPages(RecordQuery(sortId = "title", locale = Locale.GERMAN)).map { it.title() }
        val swedish = allPages(RecordQuery(sortId = "title", locale = Locale.forLanguageTag("sv"))).map { it.title() }

        assertEquals(listOf("Apfel", "\u00C4pfel", "Zebra"), german)
        assertEquals(listOf("Apfel", "Zebra", "\u00C4pfel"), swedish)
    }

    @Test
    fun restrictsTheListToGivenIdsInEveryOrder() = runBlocking {
        val records = (0 until 5).map { item(createdAt = T0.plusSeconds(it.toLong()), title = "Item $it") }
        records.forEach { store.save(it) }
        val wanted = setOf(records[1].id, records[3].id)
        val unknown = RecordId.random()

        val byOrder = listOf("newest", "oldest", "title").map { sort ->
            allPages(RecordQuery(sortId = sort, ids = wanted + unknown, locale = Locale.ENGLISH)).map { it.id }.toSet()
        }

        assertEquals(List(3) { wanted }, byOrder)
        assertEquals(2, store.count(RecordQuery(ids = wanted)))
        assertEquals(0, store.count(RecordQuery(ids = emptySet())))
        assertEquals(1, store.count(RecordQuery(ids = wanted, search = RecordSearch("item 3", foldDiacritics = true))))
    }

    @Test
    fun restrictsToMoreIdsThanSqliteBindsParameters() = runBlocking {
        val records = List(3) { item() }
        records.forEach { store.save(it) }
        val many = List(MANY_IDS) { RecordId.random() }.toSet() + records.map { it.id }

        assertEquals(3, store.count(RecordQuery(ids = many)))
    }

    @Test
    fun filtersOnEnabledIncludingNotSet() = runBlocking {
        val yes = item().with(MasterFields.ENABLED, FieldValue.Bool(true))
        val no = item().with(MasterFields.ENABLED, FieldValue.Bool(false))
        val notSet = item()
        listOf(yes, no, notSet).forEach { store.save(it) }

        fun ids(value: FilterValue) = runBlocking {
            allPages(RecordQuery(filters = mapOf("enabled" to value))).map { it.id }
        }
        assertEquals(listOf(yes.id), ids(FilterValue.Equals(FieldValue.Bool(true))))
        assertEquals(listOf(no.id), ids(FilterValue.Equals(FieldValue.Bool(false))))
        assertEquals(listOf(notSet.id), ids(FilterValue.NotSet))
        assertEquals(1, store.count(RecordQuery(filters = mapOf("enabled" to FilterValue.NotSet))))
    }

    @Test
    fun searchMatchesTitleAndDescriptionWithOptionalDiacriticFolding() = runBlocking {
        val cafe = item(title = "Caf\u00E9 order")
        val described = item(title = "Other").with(MasterFields.DESCRIPTION, FieldValue.Text.of("Second CAFE visit"))
        val unrelated = item(title = "Unrelated")
        listOf(cafe, described, unrelated).forEach { store.save(it) }

        fun ids(text: String, fold: Boolean) = runBlocking {
            allPages(RecordQuery(search = RecordSearch(text, fold))).map { it.id }.toSet()
        }
        assertEquals(setOf(cafe.id, described.id), ids("cafe", fold = true))
        assertEquals(setOf(described.id), ids("cafe", fold = false))
        assertEquals(setOf(cafe.id), ids("CAF\u00C9", fold = false))
        assertEquals(setOf(cafe.id, described.id, unrelated.id), ids("  ", fold = true))
        assertEquals(2, store.count(RecordQuery(search = RecordSearch("cafe", foldDiacritics = true))))
    }

    @Test
    fun searchFilterAndSortCombine() = runBlocking {
        val match = item(title = "b sample").with(MasterFields.ENABLED, FieldValue.Bool(true))
        val first = item(title = "a sample").with(MasterFields.ENABLED, FieldValue.Bool(true))
        val disabled = item(title = "c sample").with(MasterFields.ENABLED, FieldValue.Bool(false))
        listOf(match, first, disabled).forEach { store.save(it) }

        val query = RecordQuery(
            sortId = "title",
            filters = mapOf("enabled" to FilterValue.Equals(FieldValue.Bool(true))),
            search = RecordSearch("sample", foldDiacritics = true),
            locale = Locale.ENGLISH
        )
        assertEquals(listOf(first.id, match.id), allPages(query, limit = 1).map { it.id })
    }

    @Test
    fun rejectsUnknownQueriesAndForeignKeys() {
        listOf(
            RecordQuery(sortId = "rate"),
            RecordQuery(filters = mapOf("rate" to FilterValue.NotSet)),
            RecordQuery(filters = mapOf("enabled" to FilterValue.Equals(FieldValue.Text.of("yes"))))
        ).forEach { query ->
            assertThrows(IllegalArgumentException::class.java) { runBlocking { store.count(query) } }
        }
        listOf(PageKey("not a key"), PageKey("title:00:${RecordId.random()}")).forEach { key ->
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { store.loadPage(RecordQuery(), key, limit = 3) }
            }
        }
    }

    private suspend fun allPages(query: RecordQuery, limit: Int = 2): List<Record> {
        val seen = mutableListOf<Record>()
        var key: PageKey? = null
        do {
            val page = store.loadPage(query, key, limit)
            seen += page.items
            key = page.next
        } while (key != null)
        return seen
    }

    private fun Record.title() = (values.getValue(MasterFields.TITLE) as FieldValue.Text).value

    @Test
    fun deleteReturnsOnlyTheDeletedIds() = runBlocking {
        val kept = item()
        val gone = item()
        store.save(kept)
        store.save(gone)
        val unknown = RecordId.random()

        assertEquals(setOf(gone.id), store.delete(setOf(gone.id, unknown)))
        assertEquals(setOf(kept.id), store.existingIds(setOf(kept.id, gone.id, unknown)))
    }

    @Test
    fun deleteExpiredUsesTheCreationTime() = runBlocking {
        val old = item(createdAt = T0, updatedAt = T0.plusSeconds(3600))
        val atCutoff = item(createdAt = T0.plusSeconds(60))
        store.save(old)
        store.save(atCutoff)

        assertEquals(1, store.countExpired(T0.plusSeconds(60), ZoneOffset.UTC))
        assertEquals(setOf(old.id), store.deleteExpired(T0.plusSeconds(60), ZoneOffset.UTC))
        assertEquals(setOf(atCutoff.id), store.existingIds(setOf(old.id, atCutoff.id)))
    }

    @Test
    fun existingIdsAndDeleteWorkBeyondOneQueryChunk() = runBlocking {
        val saved = (0 until 3).map { item() }.onEach { store.save(it) }.map { it.id }
        val candidates = saved.toSet() + (0 until MasterRecordStore.CHUNK * 2).map { RecordId.random() }

        assertEquals(saved.toSet(), store.existingIds(candidates))
        assertEquals(saved.toSet(), store.delete(candidates))
    }

    @Test
    fun observeFollowsTheItem() = runBlocking {
        val record = item()
        store.save(record)
        assertEquals(record, store.observe(record.id).first())
        store.deleteAll()
        assertNull(store.observe(record.id).first())
        assertEquals(0, store.count(RecordQuery()))
    }

    private fun Record.with(field: com.businessdatamanager.core.model.field.FieldId, value: FieldValue) =
        copy(values = values + (field to value))

    private companion object {
        const val MANY_IDS = 40_000

        /** Older SQLite versions say "SEARCH TABLE items". */
        val SEARCH = Regex("^SEARCH (TABLE )?items USING INDEX")
    }
}
