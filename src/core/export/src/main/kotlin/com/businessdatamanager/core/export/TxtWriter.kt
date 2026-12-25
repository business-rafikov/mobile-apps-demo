package com.businessdatamanager.core.export

import android.icu.text.NumberFormat
import android.icu.util.Currency
import android.text.TextUtils
import android.view.View
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.record.RecordId
import java.io.OutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The human-readable text file (`claude/features/export.md`, *Text*). */
internal object TxtWriter : ExportWriter {
    override suspend fun write(document: ExportDocument, out: OutputStream): List<RecordId> {
        val texts = document.options.texts
        val isRtl = TextUtils.getLayoutDirectionFromLocale(texts.locale) == View.LAYOUT_DIRECTION_RTL
        val values = TxtValues(document.options, isRtl)
        val writer = out.writer(Charsets.UTF_8).buffered()
        fun line(label: String, value: String) {
            writer.append(label).append(": ").append(value).append('\n')
        }
        if (isRtl) writer.append(RLM)
        val ids = mutableListOf<RecordId>()
        document.rows.collect { row ->
            row.cells.forEachIndexed { index, cell -> line(document.columns[index].header, values.shown(cell)) }
            writer.append(SEPARATOR)
            ids += row.recordId
        }
        if (document.summary.isNotEmpty()) {
            writer.append(texts.summary).append('\n')
            document.summary.forEach { line(texts.label(it.label), values.shown(it.cell)) }
            writer.append(SEPARATOR)
        }
        line(texts.created, values.shown(ExportCell.DateTime(document.options.createdAt)))
        writer.append(texts.verifyResults).append('\n')
        writer.flush()
        return ids
    }

    private const val RLM = '\u200F'
    private val SEPARATOR = "-".repeat(40) + "\n"
}

/** Values in the format region, isolated from right-to-left text around them. */
private class TxtValues(private val options: ExportOptions, private val isRtl: Boolean) {
    private val texts = options.texts
    private val region = (options.region as? ExportRegion.Localized)?.locale
    private val numbers = region?.let { NumberFormat.getNumberInstance(it) }
    private val percents = region?.let { NumberFormat.getPercentInstance(it) }
    private val date = localized(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        ?: DateTimeFormatter.ISO_LOCAL_DATE
    private val dateTime = localized(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

    private fun localized(formatter: DateTimeFormatter) = region?.let { formatter.withLocale(it) }

    fun shown(cell: ExportCell): String {
        // Further lines are indented, so text never looks like the next field.
        val text = text(cell).replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\n    ")
        return when {
            !isRtl -> text
            cell is ExportCell.Code -> "$LRI$text$PDI"
            else -> "$FSI$text$PDI"
        }
    }

    private fun text(cell: ExportCell): String = when (cell) {
        ExportCell.Empty -> texts.notSet
        is ExportCell.Text -> cell.value
        is ExportCell.Code -> cell.value
        is ExportCell.Number -> format(numbers, cell.value, cell.value.scale())
        is ExportCell.Money -> money(cell)
        is ExportCell.Percent -> percent(cell.value)
        is ExportCell.Date -> date(cell.value)
        is ExportCell.DateTime -> dateTime(cell.value)
        is ExportCell.Bool -> texts.boolean(cell.value)
        is ExportCell.Choice -> texts.choice(cell)
        is ExportCell.Error -> texts.error(cell.code)
    }

    private fun money(cell: ExportCell.Money): String {
        val format = region?.let { NumberFormat.getCurrencyInstance(it) }
            ?: return "${cell.value.toPlainString()} ${cell.currencyCode}"
        format.currency = Currency.getInstance(cell.currencyCode)
        return format(format, cell.value, maxOf(cell.value.scale(), format.minimumFractionDigits))
    }

    private fun percent(value: BigDecimal): String =
        if (percents == null) "${value.toPlainString()} %" else format(percents, value.movePointLeft(2), value.scale())

    private fun format(format: NumberFormat?, value: BigDecimal, digits: Int): String {
        if (format == null) return value.toPlainString()
        format.minimumFractionDigits = digits.coerceAtLeast(0)
        format.maximumFractionDigits = digits.coerceAtLeast(0)
        return format.format(value)
    }

    private fun date(value: LocalDate): String = date.format(value)

    private fun dateTime(value: Instant): String = dateTime?.format(value.atZone(options.zone)) ?: value.toString()

    private companion object {
        const val LRI = '\u2066'
        const val FSI = '\u2068'
        const val PDI = '\u2069'
    }
}
