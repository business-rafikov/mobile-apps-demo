package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ColumnHeader
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportColumn
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.record.RecordId
import java.io.OutputStream
import java.util.Currency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What a writer puts into the file: resolved headers, and rows whose cells match [columns]. */
internal class ExportDocument(
    val columns: List<Column>,
    val rows: Flow<ExportRow>,
    val summary: List<SummaryRow>,
    val options: ExportOptions
) {
    class Column(val header: String, val type: CellType)
}

/** Writes one format. */
internal fun interface ExportWriter {
    /**
     * Streams [document] into [out], which stays open.
     *
     * @return the exported records in the order of the file
     */
    suspend fun write(document: ExportDocument, out: OutputStream): List<RecordId>
}

/**
 * With "Include value keys", every choice column is followed by a column with the stable keys. In CSV files, which
 * have no number formats, every money column is followed by a column with the currency codes.
 */
internal suspend fun ExportSource.document(
    selection: RecordSelection,
    format: ExportFormat,
    options: ExportOptions
): ExportDocument {
    val source = columns(format)
    val added = source.map { it.addedColumn(format, options) }
    val columns = source.flatMapIndexed { index, column ->
        listOfNotNull(ExportDocument.Column(column.header(options.texts), column.type), added[index])
    }
    val rows = rows(selection, format).map { row ->
        val cells = row.cells.flatMapIndexed { index, cell ->
            if (added[index] == null) listOf(cell) else listOf(cell, cell.code())
        }
        ExportRow(row.recordId, cells)
    }
    return ExportDocument(columns, rows, summary(selection, format), options)
}

private fun ExportColumn.addedColumn(format: ExportFormat, options: ExportOptions): ExportDocument.Column? = when {
    type == CellType.Choice && options.includeValueKeys -> ExportDocument.Column(key, CellType.StringCode)

    type == CellType.Money && format == ExportFormat.CSV ->
        ExportDocument.Column("${header(options.texts)}: ${options.texts.currency}", CellType.StringCode)

    else -> null
}

/** The content of the added column. */
private fun ExportCell.code(): ExportCell = when (this) {
    is ExportCell.Choice -> ExportCell.Code(key)
    is ExportCell.Money -> ExportCell.Code(currencyCode)
    else -> ExportCell.Empty
}

private fun ExportColumn.header(texts: ExportTexts): String = when (val header = header) {
    is ColumnHeader.Label -> texts.label(header.label)
    is ColumnHeader.Option -> "${texts.label(header.field)}: ${texts.label(header.option)}"
    is ColumnHeader.MessengerName -> "${texts.label(header.field)}: ${texts.messenger}"
    is ColumnHeader.BarcodeFormat -> "${texts.label(header.field)}: ${texts.format}"
}

/** A choice without a label is a currency, named by the platform. */
internal fun ExportTexts.choice(cell: ExportCell.Choice): String = cell.label?.let(::label)
    ?: runCatching { Currency.getInstance(cell.key).getDisplayName(locale) }.getOrDefault(cell.key)

internal fun ExportTexts.boolean(value: Boolean?): String = when (value) {
    true -> yes
    false -> no
    null -> notSet
}
