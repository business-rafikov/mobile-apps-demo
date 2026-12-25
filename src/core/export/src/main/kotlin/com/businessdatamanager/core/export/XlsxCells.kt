package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Currency

/**
 * Cells as SpreadsheetML (`claude/features/export.md`, *Spreadsheet*): numbers, money, percentages and dates stay
 * values with a number format, everything else is an inline string. An empty cell is written too, so the following
 * ones keep their column.
 */
internal class XlsxCells(private val options: ExportOptions, private val styles: XlsxStyles) {
    private val texts = options.texts

    fun header(text: String) = string(text, XlsxStyles.HEADER)

    /** @param type the column's type, for its number of fraction digits; `null` = as many as the value has */
    fun xml(cell: ExportCell, type: CellType?): String = when (cell) {
        ExportCell.Empty -> "<c/>"

        is ExportCell.Text -> string(cell.value)

        is ExportCell.Code -> string(cell.value)

        is ExportCell.Bool -> string(texts.boolean(cell.value))

        is ExportCell.Choice -> string(texts.choice(cell))

        is ExportCell.Error -> string(texts.error(cell.code))

        is ExportCell.Number ->
            number(cell.value, "#,##0" + fraction((type as? CellType.Number)?.scale ?: digits(cell.value)))

        is ExportCell.Money -> money(cell)

        is ExportCell.Percent -> number(
            cell.value.movePointLeft(PERCENT_SHIFT),
            "0" + fraction((type as? CellType.Percent)?.scale ?: digits(cell.value)) + "%"
        )

        is ExportCell.Date -> date(cell.value)

        is ExportCell.DateTime -> dateTime(cell.value)
    }

    private fun money(cell: ExportCell.Money): String {
        val usual = runCatching { Currency.getInstance(cell.currencyCode).defaultFractionDigits }.getOrDefault(0)
        return number(cell.value, "#,##0${fraction(maxOf(usual, digits(cell.value)))}\\ [\$${cell.currencyCode}]")
    }

    private fun date(value: LocalDate): String =
        if (value < FIRST_DATE) string(value.toString()) else styled(serial(value).toString(), XlsxStyles.DATE)

    private fun dateTime(value: Instant): String {
        val local = LocalDateTime.ofInstant(value, options.zone)
        if (local.toLocalDate() < FIRST_DATE) return string(local.toString())
        val time = BigDecimal(
            local.toLocalTime().toSecondOfDay()
        ).divide(DAY_SECONDS, TIME_DIGITS, RoundingMode.HALF_UP)
        return styled((BigDecimal(serial(local.toLocalDate())) + time).toPlainString(), XlsxStyles.DATE_TIME)
    }

    private fun serial(date: LocalDate): Long = ChronoUnit.DAYS.between(EPOCH, date)

    private fun number(value: BigDecimal, format: String) = styled(value.toPlainString(), styles.of(format))

    private fun styled(value: String, style: Int) = "<c s=\"$style\"><v>$value</v></c>"

    private fun string(text: String, style: Int = 0): String {
        val attribute = if (style == 0) "" else " s=\"$style\""
        val shown = if (text.length > MAX_TEXT) text.take(MAX_TEXT - 1) + "…" else text
        return "<c$attribute t=\"inlineStr\"><is><t xml:space=\"preserve\">${XlsxText.escape(shown)}</t></is></c>"
    }

    private fun fraction(digits: Int) = if (digits > 0) "." + "0".repeat(digits) else ""

    private fun digits(value: BigDecimal) = value.stripTrailingZeros().scale().coerceAtLeast(0)

    private companion object {
        /** Day 0 of the date system, shifted for its non-existent 1900-02-29. */
        val EPOCH: LocalDate = LocalDate.of(1899, 12, 30)

        /** Earlier dates have no correct day number; they are written as ISO text. */
        val FIRST_DATE: LocalDate = LocalDate.of(1900, 3, 1)
        val DAY_SECONDS: BigDecimal = BigDecimal(86_400)
        const val TIME_DIGITS = 10
        const val PERCENT_SHIFT = 2

        /** The most characters a cell may hold. */
        const val MAX_TEXT = 32_767
    }
}

/** Text inside XML: characters XML cannot carry are dropped, and text that looks like an OOXML escape is kept. */
internal object XlsxText {
    private val ESCAPE_LIKE = Regex("_(?=x[0-9A-Fa-f]{4}_)")

    fun escape(text: String): String = buildString {
        val source = ESCAPE_LIKE.replace(text, "_x005F_")
        var index = 0
        while (index < source.length) {
            val code = source.codePointAt(index)
            index += Character.charCount(code)
            when {
                code == '&'.code -> append("&amp;")
                code == '<'.code -> append("&lt;")
                code == '>'.code -> append("&gt;")
                code == '"'.code -> append("&quot;")
                code == '\r'.code -> append("&#13;")
                isAllowed(code) -> appendCodePoint(code)
            }
        }
    }

    private fun isAllowed(code: Int) = when {
        code < ' '.code -> code == '\n'.code || code == '\t'.code
        code in Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code -> false
        else -> code != NOT_A_CHARACTER && code != NOT_A_CHARACTER - 1
    }

    private const val NOT_A_CHARACTER = 0xFFFF
}
