package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TxtWriterTest {
    private val line = "-".repeat(40)

    private fun txt(source: FakeSource, options: ExportOptions = options()) =
        export(source, ExportFormat.TXT, options).toString(Charsets.UTF_8)

    @Test
    fun recordsAreBlocksWithASummaryAndTheNote() {
        val source = source(
            CellType.Text to ExportCell.Text("Two\r\nT1: lines"),
            CellType.Boolean to ExportCell.Bool(null),
            CellType.Text to ExportCell.Empty,
            summary = listOf(SummaryRow(TextRes(9), number("1234.50")))
        )
        val expected = "T0: Two\n    T1: lines\nT1: Not set\nT2: Not set\n$line\nSummary\nT9: 1,234.50\n$line\n" +
            "Created: 2026-12-23T09:00:00Z\n$VERIFY\n"
        val machine = txt(source, options(region = null))
        assertEquals(expected.replace("1,234.50", "1234.50"), machine)
        assertTrue(txt(source).contains("T9: 1,234.50\n"))
    }

    @Test
    fun valuesFollowTheRegion() {
        val text = txt(
            source(
                CellType.Percent(1) to ExportCell.Percent(BigDecimal("19.5")),
                CellType.Money to ExportCell.Money(BigDecimal("1234.5"), "EUR"),
                CellType.Date to ExportCell.Date(LocalDate.of(2026, 12, 23))
            ),
            options(region = Locale.GERMANY)
        ).replace('\u00A0', ' ')
        assertTrue(text, text.startsWith("T0: 19,5 %\nT1: 1.234,50 €\nT2: 23.12.2026\n"))
    }

    @Test
    fun rightToLeftLanguagesIsolateTheValues() {
        val source = source(CellType.StringCode to ExportCell.Code("+49170"), CellType.Text to ExportCell.Text("abc"))
        val text = txt(source, options(language = Locale.forLanguageTag("ar")))
        assertTrue(text, text.startsWith("\u200FT0: \u2066+49170\u2069\nT1: \u2068abc\u2069\n"))
    }
}
