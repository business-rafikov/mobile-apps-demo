package com.businessdatamanager.core.model.export

import com.businessdatamanager.core.model.text.TextRes
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * The export of a common section, whose list is in memory already (`claude/features/export.md`, *Columns of the common
 * sections*): exactly the records it was created with, whatever selection is asked for.
 *
 * @param rows one row per record with a cell for each of [columns]; collected when the export runs
 */
class ListExportSource(private val columns: List<ExportColumn>, private val rows: Flow<ExportRow>) : ExportSource {
    override fun columns(format: ExportFormat): List<ExportColumn> = columns

    override fun rows(selection: RecordSelection, format: ExportFormat): Flow<ExportRow> = rows

    override suspend fun summary(selection: RecordSelection, format: ExportFormat): List<SummaryRow> = emptyList()

    companion object {
        /** @param label the string resource of the header */
        fun column(key: String, label: Int, type: CellType = CellType.Text) =
            ExportColumn(key, ColumnHeader.Label(TextRes(label)), type)

        fun text(value: String?): ExportCell = value?.let(ExportCell::Text) ?: ExportCell.Empty

        fun time(value: Instant?): ExportCell = value?.let(ExportCell::DateTime) ?: ExportCell.Empty

        /** The names of linked records, never their IDs. */
        fun names(values: Collection<String>): ExportCell =
            text(values.sorted().joinToString(NAME_SEPARATOR).ifEmpty { null })

        private const val NAME_SEPARATOR = "; "
    }
}
