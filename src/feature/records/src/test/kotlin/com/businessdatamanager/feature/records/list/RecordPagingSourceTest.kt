package com.businessdatamanager.feature.records.list

import android.database.SQLException
import androidx.paging.PagingConfig
import androidx.paging.PagingSource.LoadResult
import androidx.paging.testing.TestPager
import com.businessdatamanager.core.forms.RecordPagingSource
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.Page
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordReader
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The store's keyset pages through Paging 3 (claude/main/architecture.md, *Domain contracts*). */
class RecordPagingSourceTest {
    private val config = PagingConfig(pageSize = 2, initialLoadSize = 2, enablePlaceholders = false)

    @Test
    fun pagesFollowTheStoresCursorUntilTheLastPage() = runBlocking {
        val pager = TestPager(config, RecordPagingSource(FakeReader(records(5)), RecordQuery()))

        val first = pager.refresh() as LoadResult.Page
        val second = pager.append() as LoadResult.Page
        val last = pager.append() as LoadResult.Page

        assertEquals(listOf("r0", "r1"), first.data.map { it.title() })
        assertEquals(listOf("r2", "r3"), second.data.map { it.title() })
        assertEquals(listOf("r4"), last.data.map { it.title() })
        assertNull(last.nextKey)
        assertNull(first.prevKey)
    }

    @Test
    fun storageErrorsBecomeAnErrorState() = runBlocking {
        val failing = object : RecordReader by FakeReader(emptyList()) {
            override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> =
                throw SQLException("disk")
        }

        assertTrue(TestPager(config, RecordPagingSource(failing, RecordQuery())).refresh() is LoadResult.Error)
    }

    private fun Record.title() = (values[TITLE] as FieldValue.Text).value

    /** Pages by position; the cursor is the index of the next record. */
    private class FakeReader(private val records: List<Record>) : RecordReader {
        override suspend fun count(query: RecordQuery) = records.size

        override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> {
            val from = after?.value?.toInt() ?: 0
            val to = (from + limit).coerceAtMost(records.size)
            return Page(records.subList(from, to), PageKey(to.toString()).takeIf { to < records.size })
        }

        override suspend fun countExpired(cutoff: Instant, zone: ZoneId) = error("unused")

        override suspend fun load(id: RecordId) = records.firstOrNull { it.id == id }

        override fun observe(id: RecordId): Flow<Record?> = flowOf(records.firstOrNull { it.id == id })

        override fun changes(): Flow<Unit> = flowOf(Unit)

        override suspend fun existingIds(candidates: Set<RecordId>) = candidates
    }

    private companion object {
        val TITLE = FieldId("title")

        fun records(count: Int) = (0 until count).map {
            Record(RecordId.random(), mapOf(TITLE to FieldValue.Text.of("r$it")), Instant.EPOCH, Instant.EPOCH)
        }
    }
}
