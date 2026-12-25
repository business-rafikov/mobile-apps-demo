package com.businessdatamanager.core.model.export

import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordReader
import java.util.Currency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * An [ExportSource] built from the domain's export profiles and [FieldExportMapper]. Domains use it instead of
 * writing their own row mapping; they supply only the summary values.
 *
 * @param appCurrency the app currency setting, for money values without their own currency (claude/data/common-db.md)
 * @param summaryValues the domain's summary over the selected records, in the profile's summary order
 */
class ProfileExportSource(
    private val config: DomainConfig,
    private val reader: RecordReader,
    private val appCurrency: suspend () -> Currency?,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val summaryValues: suspend (RecordSelection, ExportFormat) -> List<SummaryRow> = { _, _ -> emptyList() }
) : ExportSource {
    private val fieldsById = config.fields.associateBy { it.id }
    private val calculationsById = config.calculations.associateBy { it.id }

    override fun columns(format: ExportFormat): List<ExportColumn> = items(format).flatMap { item ->
        when (item) {
            is ExportItem.Field -> fieldsById[item.id]?.let { FieldExportMapper.columns(it) }.orEmpty()
            is ExportItem.Calc -> listOfNotNull(calculationsById[item.id]?.let { FieldExportMapper.column(it) })
            is ExportItem.Domain -> listOf(item.column.column)
        }
    }

    override fun rows(selection: RecordSelection, format: ExportFormat): Flow<ExportRow> = flow {
        val currency = appCurrency()
        records(selection).collect { record -> emit(row(record, format, currency)) }
    }

    override suspend fun summary(selection: RecordSelection, format: ExportFormat): List<SummaryRow> =
        summaryValues(selection, format)

    private fun row(record: Record, format: ExportFormat, currency: Currency?) = ExportRow(
        recordId = record.id,
        cells = items(format).flatMap { item ->
            when (item) {
                is ExportItem.Field ->
                    fieldsById[item.id]?.let { FieldExportMapper.cells(it, record.values, currency) }.orEmpty()

                is ExportItem.Calc -> listOfNotNull(
                    calculationsById[item.id]?.let { FieldExportMapper.cell(it, it.compute(record.values), currency) }
                )

                is ExportItem.Domain -> listOf(item.column.cell(record.values))
            }
        }
    )

    private fun records(selection: RecordSelection): Flow<Record> = flow {
        when (selection) {
            is RecordSelection.Ids -> selection.ids.forEach { id -> reader.load(id)?.let { emit(it) } }
            is RecordSelection.Filtered -> pages(selection.query).collect { emit(it) }
            RecordSelection.All -> pages(RecordQuery()).collect { emit(it) }
        }
    }

    // Keyset paging keeps memory flat for large exports (claude/main/robustness.md).
    private fun pages(query: RecordQuery): Flow<Record> = flow {
        var key: PageKey? = null
        do {
            val page = reader.loadPage(query, key, pageSize)
            page.items.forEach { emit(it) }
            key = page.next
        } while (key != null)
    }

    private fun items(format: ExportFormat) = config.exportProfiles[format]?.items.orEmpty()

    private companion object {
        const val DEFAULT_PAGE_SIZE = 200
    }
}
