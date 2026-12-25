package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvWriterTest {
    private fun csv(source: FakeSource, options: ExportOptions = options()) =
        export(source, ExportFormat.CSV, options).toString(Charsets.UTF_8)

    private fun row(cell: ExportCell, options: ExportOptions = options()) =
        csv(source(CellType.Text to cell), options).removePrefix("\uFEFFT0\r\n").removeSuffix("\r\n")

    @Test
    fun startsWithABomAndEndsLinesWithCrLf() {
        val source = source(CellType.Text to ExportCell.Text("a"), CellType.Text to ExportCell.Empty)
        assertEquals("\uFEFFT0,T1\r\na,\r\n", csv(source))
    }

    @Test
    fun quotesWhatWouldBreakTheTable() {
        assertEquals("\"a,b\"", row(ExportCell.Text("a,b")))
        assertEquals("a,b", row(ExportCell.Text("a,b"), options(delimiter = '\t')))
        assertEquals("\"say \"\"hi\"\"\"", row(ExportCell.Text("say \"hi\"")))
        assertEquals("\"two\nlines\"", row(ExportCell.Text("two\nlines")))
    }

    @Test
    fun everyFormulaStartIsNeutralized() {
        assertEquals("'=1+1", row(ExportCell.Text("=1+1")))
        assertEquals("'+491701234567", row(ExportCell.Code("+491701234567")))
        assertEquals("'-2", row(ExportCell.Text("-2")))
        assertEquals("'@SUM(A1)", row(ExportCell.Text("@SUM(A1)")))
        assertEquals("\"'\r=1\"", row(ExportCell.Text("\r=1")))
        assertEquals("'\t=1", row(ExportCell.Text("\t=1")))
    }

    @Test
    fun negativeNumbersStayNumbers() {
        assertEquals("-5.00", row(number("-5.00")))
        assertEquals("-19.5", row(ExportCell.Percent(BigDecimal("-19.5"))))
        assertEquals("\"-5,00\"", row(number("-5.00"), options(region = Locale.GERMANY, delimiter = ',')))
    }

    @Test
    fun moneyIsFollowedByItsCurrency() {
        val source = FakeSource(
            listOf(
                CellType.Money to listOf(ExportCell.Money(BigDecimal("-5.00"), "EUR"), ExportCell.Empty),
                CellType.Text to listOf(ExportCell.Text("a"), ExportCell.Text("b"))
            )
        )
        assertEquals("\uFEFFT0,T0: Currency,T1\r\n-5.00,EUR,a\r\n,,b\r\n", csv(source))
    }

    @Test
    fun valuesFollowTheRegion() {
        val germany = options(region = Locale.GERMANY)
        assertEquals("1234567,50", row(number("1234567.50"), germany))
        assertEquals("19,5", row(ExportCell.Percent(BigDecimal("19.5")), germany))
        assertEquals("23.12.2026", row(ExportCell.Date(LocalDate.of(2026, 12, 23)), germany))
        assertEquals("23.12.2026 10:00", row(ExportCell.DateTime(CREATED), germany))
        assertEquals("12/23/2026", row(ExportCell.Date(LocalDate.of(2026, 12, 23))))
        assertEquals(
            "\uFEFFT0;T1\r\n1,5;x\r\n",
            csv(
                source(
                    CellType.Text to number("1.5"),
                    CellType.Text to ExportCell.Text("x")
                ),
                germany
            )
        )
    }

    @Test
    fun numbersKeepAsciiDigitsInEveryRegion() {
        listOf("ar-EG", "fa-IR", "mr-IN", "my-MM").forEach {
            val text = row(number("1234.5"), options(region = Locale.forLanguageTag(it), delimiter = '\t'))
            assertEquals(it, "1234.5", text.replace(',', '.'))
        }
    }

    @Test
    fun machineFormatIsIsoWithoutWords() {
        val machine = options(region = null)
        assertEquals("1234.50", row(number("1234.50"), machine))
        assertEquals("2026-12-23", row(ExportCell.Date(LocalDate.of(2026, 12, 23)), machine))
        assertEquals("2026-12-23T09:00:00Z", row(ExportCell.DateTime(CREATED), machine))
        assertEquals("true", row(ExportCell.Bool(true), machine))
        assertEquals("", row(ExportCell.Bool(null), machine))
    }

    @Test
    fun wordsComeInTheExportLanguage() {
        assertEquals("No", row(ExportCell.Bool(false)))
        assertEquals("Not set", row(ExportCell.Bool(null)))
        assertEquals("T7", row(ExportCell.Choice("card", TextRes(7))))
        assertEquals("Euro", row(ExportCell.Choice("EUR", null)))
        assertEquals("Error DIVISION_BY_ZERO", row(ExportCell.Error(CalcErrorCode.DIVISION_BY_ZERO)))
    }

    @Test
    fun valueKeysGetAColumnOfTheirOwn() {
        val source = source(
            CellType.Choice to ExportCell.Choice("card", TextRes(7)),
            CellType.DateTime to ExportCell.DateTime(Instant.EPOCH)
        )
        assertEquals(
            "\uFEFFT0,key0,T1\r\nT7,card,01/01/1970 01:00\r\n".replace("01/01/1970", "1/1/1970"),
            csv(source, options(keys = true))
        )
    }
}
