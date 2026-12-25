package com.businessdatamanager.core.export

import android.text.TextUtils
import android.view.View
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.record.RecordId
import java.io.OutputStream
import java.io.Writer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A small SpreadsheetML writer (`claude/features/export.md`, *Spreadsheet*). Sheets are streamed with inline strings;
 * the styles they used are written last. Text is never written as a formula.
 */
internal object XlsxWriter : ExportWriter {
    override suspend fun write(document: ExportDocument, out: OutputStream): List<RecordId> {
        val zip = ZipOutputStream(out)
        val writer = zip.writer(Charsets.UTF_8).buffered()
        val texts = document.options.texts
        val names = SheetNames.of(texts.records, texts.summary)
        val styles = XlsxStyles()
        fun part(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            writer.append(content).flush()
            zip.closeEntry()
        }
        part("[Content_Types].xml", XlsxParts.CONTENT_TYPES)
        part("_rels/.rels", XlsxParts.ROOT_RELATIONS)
        part("xl/workbook.xml", XlsxParts.workbook(names))
        part("xl/_rels/workbook.xml.rels", XlsxParts.WORKBOOK_RELATIONS)

        zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
        val ids = records(document, SheetWriter(writer, XlsxCells(document.options, styles)))
        writer.flush()
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
        summary(document, SheetWriter(writer, XlsxCells(document.options, styles)))
        writer.flush()
        zip.closeEntry()

        part("xl/styles.xml", styles.xml())
        zip.finish()
        return ids
    }

    private suspend fun records(document: ExportDocument, sheet: SheetWriter): List<RecordId> {
        val ids = mutableListOf<RecordId>()
        sheet.start(document.columns.size, frozenHeader = true, isRtl = document.isRtl)
        sheet.headerRow(document.columns.map { it.header })
        document.rows.collect { row ->
            sheet.row(row.cells.mapIndexed { index, cell -> cell to document.columns[index].type })
            ids += row.recordId
        }
        sheet.end()
        return ids
    }

    private fun summary(document: ExportDocument, sheet: SheetWriter) {
        val texts = document.options.texts
        fun text(value: String) = ExportCell.Text(value) to null
        sheet.start(columns = 2, frozenHeader = false, isRtl = document.isRtl)
        document.summary.forEach { sheet.row(listOf(text(texts.label(it.label)), it.cell to null)) }
        sheet.row(listOf(text(texts.created), ExportCell.DateTime(document.options.createdAt) to null))
        sheet.row(listOf(text(texts.verifyResults)))
        sheet.end()
    }

    private val ExportDocument.isRtl: Boolean
        get() = TextUtils.getLayoutDirectionFromLocale(options.texts.locale) == View.LAYOUT_DIRECTION_RTL
}

/** The rows of one sheet. */
private class SheetWriter(private val out: Writer, private val cells: XlsxCells) {
    private var rows = 0

    fun start(columns: Int, frozenHeader: Boolean, isRtl: Boolean) {
        out.append(XlsxParts.XML).append("<worksheet xmlns=\"${XlsxParts.MAIN}\"><sheetViews><sheetView")
        if (isRtl) out.append(" rightToLeft=\"1\"")
        out.append(" workbookViewId=\"0\">")
        if (frozenHeader) {
            out.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
        }
        out.append("</sheetView></sheetViews>")
        if (columns > 0) out.append("<cols><col min=\"1\" max=\"$columns\" width=\"$WIDTH\" customWidth=\"1\"/></cols>")
        out.append("<sheetData>")
    }

    fun headerRow(headers: List<String>) = row { headers.forEach { out.append(cells.header(it)) } }

    fun row(values: List<Pair<ExportCell, CellType?>>) =
        row { values.forEach { (cell, type) -> out.append(cells.xml(cell, type)) } }

    fun end() {
        out.append("</sheetData></worksheet>")
    }

    private fun row(content: () -> Unit) {
        check(++rows <= MAX_ROWS) { "too many rows for a sheet" }
        out.append("<row>")
        content()
        out.append("</row>")
    }

    private companion object {
        const val MAX_ROWS = 1_048_576
        const val WIDTH = 20
    }
}

/** Two different names a workbook accepts (`claude/main/localization.md` §7). */
internal class SheetNames private constructor(val records: String, val summary: String) {
    companion object {
        private const val MAX_LENGTH = 31
        private val FORBIDDEN = Regex("""[\[\]:*?/\\]""")

        fun of(records: String, summary: String): SheetNames {
            val first = clean(records).ifEmpty { "1" }
            val second = clean(summary).ifEmpty { "2" }
            return SheetNames(
                first,
                if (second.equals(first, ignoreCase = true)) second.take(MAX_LENGTH - 2) + " 2" else second
            )
        }

        private fun clean(name: String) = name.replace(FORBIDDEN, "").take(MAX_LENGTH).trim(' ', '\'')
    }
}
