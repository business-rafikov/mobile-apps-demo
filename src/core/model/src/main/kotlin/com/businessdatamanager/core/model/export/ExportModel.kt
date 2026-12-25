package com.businessdatamanager.core.model.export

import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.calc.CalculationId
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

enum class ExportFormat { XLSX, CSV, TXT }

/**
 * Which fields and calculations a format exports, in column order, and the summary content
 * (`claude/features/export.md`).
 */
data class ExportProfile(val items: List<ExportItem>, val summary: List<SummaryItem> = emptyList())

sealed interface ExportItem {
    data class Field(val id: FieldId) : ExportItem

    data class Calc(val id: CalculationId) : ExportItem

    /** A column the domain defines itself, e.g. parsed QR content (`claude/features/export.md`). */
    data class Domain(val column: DomainExportColumn) : ExportItem
}

/**
 * A domain-specific export column. Common code writes the cell like any other; only the domain knows what it
 * means. Used for content common code never interprets, such as `QR` fields (`claude/main/field-types.md`, *QR*).
 */
interface DomainExportColumn {
    val column: ExportColumn

    fun cell(values: RecordValues): ExportCell
}

/** One summary line (e.g. "Σ gross"); its value is calculated by the domain. */
data class SummaryItem(val id: String, val label: TextRes)

/**
 * The cell types of `claude/features/export.md`. How each one is written per format is owned by `:core:export`.
 *
 * @property scale fraction digits for the number format; `null` = as stored
 */
sealed interface CellType {
    data object Text : CellType

    data class Number(val scale: Int?) : CellType

    data object Money : CellType

    data class Percent(val scale: Int?) : CellType

    data object Date : CellType

    data object DateTime : CellType

    data object Boolean : CellType

    data object Choice : CellType

    /** Strings that must keep leading zeros or `+`: IDs, phone numbers, messenger identifiers. */
    data object StringCode : CellType
}

/** A column header, resolved by `:core:export` in the export language. */
sealed interface ColumnHeader {
    data class Label(val label: TextRes) : ColumnHeader

    /** `<field label>: <option label>` for a `MULTI_CHOICE` option column. */
    data class Option(val field: TextRes, val option: TextRes) : ColumnHeader

    /** `<field label>: <"Messenger" in the export language>` for the name column of `MSG_GENERAL`. */
    data class MessengerName(val field: TextRes) : ColumnHeader

    /** `<field label>: <"Format" in the export language>` for the format column of `BARCODE`. */
    data class BarcodeFormat(val field: TextRes) : ColumnHeader
}

/** @property key stable column key, e.g. `unit_price` or `payment.card` */
data class ExportColumn(val key: String, val header: ColumnHeader, val type: CellType)

/** A typed cell value; never pre-formatted (`claude/main/localization.md` §7). */
sealed interface ExportCell {
    data object Empty : ExportCell

    data class Text(val value: String) : ExportCell

    data class Number(val value: BigDecimal) : ExportCell

    data class Money(val value: BigDecimal, val currencyCode: String) : ExportCell

    /** Percentage points (`19.5`); `:core:export` writes the fraction in XLSX. */
    data class Percent(val value: BigDecimal) : ExportCell

    data class Date(val value: LocalDate) : ExportCell

    data class DateTime(val value: Instant) : ExportCell

    /** `null` = not set, written as "Not set". */
    data class Bool(val value: Boolean?) : ExportCell

    /** @property label the option label; `null` for an ISO 4217 currency, whose name comes from the platform */
    data class Choice(val key: String, val label: TextRes?) : ExportCell

    data class Code(val value: String) : ExportCell

    data class Error(val code: CalcErrorCode) : ExportCell
}

/** One record's cells, in column order. */
data class ExportRow(val recordId: RecordId, val cells: List<ExportCell>)

data class SummaryRow(val label: TextRes, val cell: ExportCell)

/** The records the user chose to export. */
sealed interface RecordSelection {
    data class Ids(val ids: Set<RecordId>) : RecordSelection

    data class Filtered(val query: RecordQuery) : RecordSelection

    data object All : RecordSelection
}
