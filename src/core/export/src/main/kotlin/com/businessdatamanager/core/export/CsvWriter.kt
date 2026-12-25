package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.record.RecordId
import java.io.OutputStream
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** CSV as in `claude/features/export.md`, *Spreadsheet*: UTF-8 with BOM, RFC 4180 quoting, CRLF line ends. */
internal object CsvWriter : ExportWriter {
    override suspend fun write(document: ExportDocument, out: OutputStream): List<RecordId> {
        val values = CsvValues(document.options)
        val delimiter = document.options.delimiter ?: values.defaultDelimiter
        val writer = out.writer(Charsets.UTF_8).buffered()
        fun line(fields: List<String>) {
            writer.append(fields.joinToString(delimiter.toString()) { quoted(it, delimiter) }).append("\r\n")
        }
        writer.append(BOM)
        line(document.columns.map { neutralized(it.header) })
        val ids = mutableListOf<RecordId>()
        document.rows.collect { row ->
            line(row.cells.map { if (it.isNumber) values.text(it) else neutralized(values.text(it)) })
            ids += row.recordId
        }
        writer.flush()
        return ids
    }

    /** Genuine numbers cannot act as a formula, so a negative one stays a number. */
    private val ExportCell.isNumber: Boolean
        get() = this is ExportCell.Number || this is ExportCell.Money || this is ExportCell.Percent

    private fun neutralized(text: String) = if (text.firstOrNull() in FORMULA_STARTS) "'$text" else text

    private fun quoted(text: String, delimiter: Char): String {
        val needsQuotes = text.any { it == delimiter || it in QUOTED } || text != text.trim()
        return if (needsQuotes) "\"${text.replace("\"", "\"\"")}\"" else text
    }

    private const val BOM = '\uFEFF'

    /** Spreadsheet apps read a cell that starts like this as a formula. */
    private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')
    private val QUOTED = setOf('"', '\r', '\n')
}

/** Cell texts of a CSV file in the format region: never grouped, always with ASCII digits. */
private class CsvValues(private val options: ExportOptions) {
    private val texts = options.texts
    private val region = (options.region as? ExportRegion.Localized)?.locale
    private val decimal = region?.let { DecimalFormatSymbols.getInstance(it.withAsciiDigits()).decimalSeparator } ?: '.'
    private val date = region?.let(::datePattern) ?: DateTimeFormatter.ISO_LOCAL_DATE
    private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    val defaultDelimiter = if (decimal == ',') ';' else ','

    fun text(cell: ExportCell): String = when (cell) {
        ExportCell.Empty -> ""
        is ExportCell.Text -> cell.value
        is ExportCell.Code -> cell.value
        is ExportCell.Number -> number(cell.value)
        is ExportCell.Money -> number(cell.value)
        is ExportCell.Percent -> number(cell.value)
        is ExportCell.Date -> date(cell.value)
        is ExportCell.DateTime -> dateTime(cell.value, options.zone)
        is ExportCell.Bool -> if (region == null) cell.value?.toString().orEmpty() else texts.boolean(cell.value)
        is ExportCell.Choice -> texts.choice(cell)
        is ExportCell.Error -> texts.error(cell.code)
    }

    private fun number(value: BigDecimal) = value.toPlainString().replace('.', decimal)

    private fun date(value: LocalDate) = date.format(value)

    private fun dateTime(value: Instant, zone: ZoneId): String =
        if (region == null) value.toString() else value.atZone(zone).let { "${date.format(it)} ${time.format(it)}" }

    /** The separator that belongs to ASCII digits, e.g. in Arabic regions. */
    private fun Locale.withAsciiDigits() =
        Locale.Builder().setLocale(this).setUnicodeLocaleKeyword("nu", "latn").build()

    /** The region's short date with a four-digit year and without invisible direction marks. */
    private fun datePattern(locale: Locale): DateTimeFormatter {
        val pattern = DateTimeFormatterBuilder
            .getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
            .replace(Regex("[yu]+"), "uuuu")
            .replace(Regex("[\\u200E\\u200F\\u061C]"), "")
        return DateTimeFormatter.ofPattern(pattern, locale)
    }
}
