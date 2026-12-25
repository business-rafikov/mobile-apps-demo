package com.businessdatamanager.core.model.export

import com.businessdatamanager.core.model.domain.TestDomainConfig
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.record.Page
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordReader
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileExportSourceTest {
    private val records = (1..5).map { n ->
        Record(
            id = RecordId.random(),
            values = mapOf(FieldId("title") to FieldValue.Text.of("r$n")),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH
        )
    }

    /** Pages of two, keyed by index. */
    private val reader = object : RecordReader {
        var pageLoads = 0

        override suspend fun count(query: RecordQuery) = records.size

        override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> {
            pageLoads++
            val start = after?.value?.toInt() ?: 0
            val end = minOf(start + limit, records.size)
            return Page(records.subList(start, end), PageKey(end.toString()).takeIf { end < records.size })
        }

        override suspend fun load(id: RecordId) = records.firstOrNull { it.id == id }

        override fun observe(id: RecordId): Flow<Record?> = flowOf(records.firstOrNull { it.id == id })

        override fun changes(): Flow<Unit> = flowOf(Unit)

        override suspend fun existingIds(candidates: Set<RecordId>) = candidates.intersect(
            records.map {
                it.id
            }.toSet()
        )

        override suspend fun countExpired(cutoff: Instant, zone: ZoneId) = error("unused")
    }

    private val source = ProfileExportSource(TestDomainConfig(), reader, { null }, pageSize = 2)

    @Test
    fun columnsFollowTheProfileAndExpandFields() {
        assertEquals(
            listOf(
                "title", "amount", "paid", "methods.cash", "methods.card", "other.messenger", "other", "date",
                "double_amount"
            ),
            source.columns(ExportFormat.XLSX).map { it.key }
        )
    }

    @Test
    fun allRecordsAreStreamedPageByPage() = runBlocking {
        val rows = source.rows(RecordSelection.All, ExportFormat.CSV).toList()
        assertEquals(records.map { it.id }, rows.map { it.recordId })
        assertEquals(3, reader.pageLoads)
        val columns = source.columns(ExportFormat.CSV)
        rows.forEach { assertEquals(columns.size, it.cells.size) }
    }

    @Test
    fun selectedIdsAreLoadedIndividually() = runBlocking {
        val selected = setOf(records[1].id, records[3].id)
        val rows = source.rows(RecordSelection.Ids(selected), ExportFormat.TXT).toList()
        assertEquals(selected, rows.map { it.recordId }.toSet())
        assertEquals(0, reader.pageLoads)
    }

    @Test
    fun calculationsAreComputedPerRow() = runBlocking {
        val record = records.first().copy(values = mapOf(FieldId("amount") to FieldValue.Decimal(BigDecimal("1.5"))))
        val single = object : RecordReader by reader {
            override suspend fun load(id: RecordId) = record
        }
        val row = ProfileExportSource(TestDomainConfig(), single, { null })
            .rows(RecordSelection.Ids(setOf(record.id)), ExportFormat.XLSX).toList().single()
        assertEquals(ExportCell.Money(BigDecimal("3.0"), "EUR"), row.cells.last())
    }

    @Test
    fun domainColumnsCarryDomainSpecificContent() = runBlocking {
        // e.g. a domain that parses its own QR content; common code only writes the cell.
        val qrLength = object : DomainExportColumn {
            override val column = ExportColumn("title_length", ColumnHeader.Label(TextRes(9)), CellType.Number(0))

            override fun cell(values: RecordValues): ExportCell =
                ExportCell.Number(((values[FieldId("title")] as FieldValue.Text).value.length).toBigDecimal())
        }
        val config = TestDomainConfig().let { c ->
            c.copy(
                exportProfiles = c.exportProfiles.mapValues { (_, p) ->
                    p.copy(items = listOf(ExportItem.Domain(qrLength)))
                }
            )
        }
        val source = ProfileExportSource(config, reader, { null })
        assertEquals(listOf("title_length"), source.columns(ExportFormat.CSV).map { it.key })
        val row = source.rows(RecordSelection.Ids(setOf(records[0].id)), ExportFormat.CSV).toList().single()
        assertEquals(listOf(ExportCell.Number(BigDecimal(2))), row.cells)
    }
}
