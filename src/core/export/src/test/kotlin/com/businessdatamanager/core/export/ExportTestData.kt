package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.calc.CalcErrorCode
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
import com.businessdatamanager.core.model.text.TextRes
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.runBlocking

internal const val VERIFY = "Verify results"
internal val CREATED: Instant = Instant.parse("2026-12-23T09:00:00Z")

internal class FakeTexts(override val locale: Locale = Locale.US) : ExportTexts {
    override val yes = "Yes"
    override val no = "No"
    override val notSet = "Not set"
    override val messenger = "Messenger"
    override val format = "Format"
    override val currency = "Currency"
    override val records = "Items: [all]"
    override val summary = "Summary"
    override val created = "Created"
    override val verifyResults = VERIFY

    override fun label(text: TextRes) = "T${text.resId}"

    override fun error(code: CalcErrorCode) = "Error ${code.name}"
}

/** Columns with one row of cells each; never a real domain. */
internal class FakeSource(
    private val columns: List<Pair<CellType, List<ExportCell>>>,
    private val summary: List<SummaryRow> = emptyList()
) : ExportSource {
    val ids = List(columns.firstOrNull()?.second?.size ?: 0) { RecordId.random() }

    override fun columns(format: ExportFormat) = columns.mapIndexed { index, (type, _) ->
        ExportColumn("key$index", ColumnHeader.Label(TextRes(index)), type)
    }

    override fun rows(selection: RecordSelection, format: ExportFormat) =
        ids.mapIndexed { row, id -> ExportRow(id, columns.map { it.second[row] }) }.asFlow()

    override suspend fun summary(selection: RecordSelection, format: ExportFormat) = summary
}

internal fun source(vararg cells: Pair<CellType, ExportCell>, summary: List<SummaryRow> = emptyList()) =
    FakeSource(cells.map { (type, cell) -> type to listOf(cell) }, summary)

internal fun options(
    region: Locale? = Locale.US,
    language: Locale = Locale.US,
    delimiter: Char? = null,
    keys: Boolean = false
) = ExportOptions(
    texts = FakeTexts(language),
    region = region?.let { ExportRegion.Localized(it) } ?: ExportRegion.Machine,
    zone = ZoneOffset.ofHours(1),
    createdAt = CREATED,
    delimiter = delimiter,
    includeValueKeys = keys
)

internal fun export(
    source: ExportSource,
    format: ExportFormat,
    options: ExportOptions = options(),
    packaging: ExportPackaging? = null
): ByteArray = ByteArrayOutputStream().also { out ->
    runBlocking { ExportFile().write(source, RecordSelection.All, format, options, packaging, out) }
}.toByteArray()

internal fun number(value: String) = ExportCell.Number(BigDecimal(value))
