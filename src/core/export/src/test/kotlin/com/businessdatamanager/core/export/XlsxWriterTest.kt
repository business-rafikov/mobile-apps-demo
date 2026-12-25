package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
class XlsxWriterTest {
    private class Cell(val type: String, val text: String, val format: String)

    private fun parts(source: FakeSource, options: ExportOptions = options()): Map<String, Element> =
        ZipInputStream(export(source, ExportFormat.XLSX, options).inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.associate { entry ->
                val xml = zip.readBytes()
                entry.name to
                    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.inputStream()).documentElement
            }
        }

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { list ->
        List(list.length) { list.item(it) as Element }
    }

    /** The cells of row [row] with the number formats the styles part gives them. */
    private fun Map<String, Element>.cells(row: Int, sheet: Int = 1): List<Cell> {
        val formats = getValue("xl/styles.xml").all("numFmt").associate {
            it.getAttribute("numFmtId") to
                it.getAttribute("formatCode")
        }
        val styles = (getValue("xl/styles.xml").all("cellXfs").single()).all("xf").map { it.getAttribute("numFmtId") }
        return getValue("xl/worksheets/sheet$sheet.xml").all("row")[row].all("c").map {
            val id = styles[it.getAttribute("s").ifEmpty { "0" }.toInt()]
            Cell(it.getAttribute("t"), it.textContent, formats[id] ?: id)
        }
    }

    private fun cell(cell: ExportCell, type: CellType = CellType.Text) = parts(source(type to cell)).cells(1).single()

    @Test
    fun numbersStayNumbersWithTheirFormat() {
        val number = cell(number("-1234.5"), CellType.Number(3))
        assertEquals(listOf("", "-1234.5", "#,##0.000"), listOf(number.type, number.text, number.format))
        val percent = cell(ExportCell.Percent(BigDecimal("19.5")), CellType.Percent(1))
        assertEquals(listOf("", "0.195", "0.0%"), listOf(percent.type, percent.text, percent.format))
        val yen = cell(ExportCell.Money(BigDecimal("1200"), "JPY"), CellType.Money)
        assertEquals(listOf("1200", "#,##0\\ [\$JPY]"), listOf(yen.text, yen.format))
        val euro = cell(ExportCell.Money(BigDecimal("0.125"), "EUR"), CellType.Money)
        assertEquals(listOf("0.125", "#,##0.000\\ [\$EUR]"), listOf(euro.text, euro.format))
    }

    @Test
    fun datesAreDayNumbers() {
        val date = cell(ExportCell.Date(LocalDate.of(1900, 3, 1)), CellType.Date)
        assertEquals(listOf("61", "14"), listOf(date.text, date.format))
        val time = cell(ExportCell.DateTime(Instant.parse("2026-12-23T11:00:00Z")), CellType.DateTime)
        assertEquals(listOf("46379.5000000000", "22"), listOf(time.text, time.format))
        val old = cell(ExportCell.Date(LocalDate.of(1899, 5, 6)), CellType.Date)
        assertEquals(listOf("inlineStr", "1899-05-06"), listOf(old.type, old.text))
    }

    @Test
    fun textIsNeverAFormulaAndCodesKeepTheirCharacters() {
        listOf("=1+1", "+49170", "-1", "@SUM(A1)", "\t=1", "007").forEach {
            val cell = cell(ExportCell.Code(it), CellType.StringCode)
            assertEquals(listOf("inlineStr", it), listOf(cell.type, cell.text))
        }
        assertTrue(parts(source(CellType.Text to ExportCell.Text("=1"))).values.none { it.all("f").isNotEmpty() })
    }

    @Test
    fun charactersXmlCannotCarryAreDropped() {
        assertEquals("a&<>\"b😀", cell(ExportCell.Text("a&<>\u0001\"\uFFFFb😀\uD83D")).text)
        assertEquals("_x005F_x000D_", cell(ExportCell.Text("_x000D_")).text)
    }

    @Test
    fun anEmptyCellKeepsTheColumns() {
        val cells = parts(source(CellType.Text to ExportCell.Empty, CellType.Text to ExportCell.Text("b"))).cells(1)
        assertEquals(listOf("", "b"), cells.map { it.text })
    }

    @Test
    fun theHeaderIsBoldAndFrozen() {
        val parts = parts(source(CellType.Text to ExportCell.Empty))
        val sheet = parts.getValue("xl/worksheets/sheet1.xml")
        assertEquals("frozen", sheet.all("pane").single().getAttribute("state"))
        assertEquals("1", sheet.all("c").first().getAttribute("s"))
        assertFalse(sheet.all("sheetView").single().hasAttribute("rightToLeft"))
        val arabic = parts(source(CellType.Text to ExportCell.Empty), options(language = Locale.forLanguageTag("ar")))
        assertEquals(
            "1",
            arabic.getValue("xl/worksheets/sheet1.xml").all("sheetView").single().getAttribute("rightToLeft")
        )
    }

    @Test
    fun theSummarySheetHasTheResultsAndTheNote() {
        val total = SummaryRow(TextRes(9), ExportCell.Money(BigDecimal("3.50"), "EUR"))
        val parts = parts(source(CellType.Text to ExportCell.Empty, summary = listOf(total)))
        assertEquals(listOf("T9", "3.50"), parts.cells(0, sheet = 2).map { it.text })
        assertEquals(listOf(VERIFY), parts.cells(2, sheet = 2).map { it.text })
        assertEquals(
            listOf("Items all", "Summary"),
            parts.getValue("xl/workbook.xml").all("sheet").map {
                it.getAttribute("name")
            }
        )
    }

    @Test
    fun sheetNamesAreShortAndDifferent() {
        val names = SheetNames.of("x".repeat(40), "X".repeat(40))
        assertEquals(31, names.records.length)
        assertEquals("X".repeat(29) + " 2", names.summary)
        assertEquals("1", SheetNames.of("[]", "b").records)
    }
}
