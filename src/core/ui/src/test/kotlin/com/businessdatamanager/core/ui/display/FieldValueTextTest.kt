package com.businessdatamanager.core.ui.display

import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.CalcResult
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.calc.CalculationId
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Saved values as list and detail screens show them (claude/main/localization.md §5, §6). */
@RunWith(RobolectricTestRunner::class)
class FieldValueTextTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val phones = LibPhoneNumbers.create(context)

    private fun text(locale: Locale, currency: Currency? = Currency.getInstance("EUR")) =
        FieldValueText(context.resources, phones, FormEnvironment(locale, currency), ZoneOffset.UTC)

    private fun format(field: FieldDefinition, value: FieldValue, locale: Locale = Locale.GERMANY) =
        text(locale).format(field, value, emptyMap())

    @Test
    fun numbersUseTheFormattingLocaleAndKeepTheirScale() {
        assertEquals("1.234,50", format(field(FieldType.NUMBER), FieldValue.Decimal(BigDecimal("1234.50"))))
        assertEquals("1,234.50", format(field(FieldType.NUMBER), FieldValue.Decimal(BigDecimal("1234.50")), Locale.US))
    }

    @Test
    fun percentagePointsAreShownAsPercent() {
        assertEquals("19.5%", format(field(FieldType.PERCENT), FieldValue.Decimal(BigDecimal("19.5")), Locale.US))
    }

    @Test
    fun moneyUsesTheAppCurrencyAndItsFractionDigits() {
        val yen = text(Locale.US, Currency.getInstance("JPY"))
            .format(field(FieldType.MONEY), FieldValue.Decimal(BigDecimal("1500")), emptyMap())

        assertEquals("¥1,500", yen)
        assertEquals(
            "$12.50",
            text(Locale.US, Currency.getInstance("USD"))
                .format(field(FieldType.MONEY), FieldValue.Decimal(BigDecimal("12.5")), emptyMap())
        )
    }

    @Test
    fun calculationResultsKeepEveryDecimal() {
        val value = CalcResult.Value(BigDecimal("0.12345"))
        assertEquals("0.12345", text(Locale.US).format(calculation(CalcOutputType.Number(scale = 2)), value))
        assertEquals(
            "7.0%",
            text(Locale.US).format(calculation(CalcOutputType.Percent(scale = 1)), CalcResult.Value(BigDecimal(7)))
        )
        assertEquals(
            "¥1,500",
            text(Locale.US).format(calculation(CalcOutputType.Money()), CalcResult.Value(BigDecimal(1500), "JPY"))
        )
    }

    private fun calculation(type: CalcOutputType) = object : Calculation {
        override val id = CalculationId("sample")
        override val label = TextRes(R.string.form_boolean_yes)
        override val inputs = emptySet<FieldId>()
        override val outputType = type

        override fun compute(values: RecordValues) = CalcResult.Empty
    }

    @Test
    fun choicesShowTheirLabels() {
        val choice = field(FieldType.CHOICE).copy(
            options = ChoiceOptions.Declared(
                listOf(
                    ChoiceOption("yes", TextRes(R.string.form_boolean_yes)),
                    ChoiceOption("no", TextRes(R.string.form_boolean_no))
                )
            )
        )

        assertEquals("No", format(choice, FieldValue.Choice("no"), Locale.US))
        assertEquals(
            "Yes and No",
            format(
                choice.copy(type = FieldType.MULTI_CHOICE),
                FieldValue.MultiChoice(setOf("no", "yes")),
                Locale.US
            )
        )
    }

    @Test
    fun booleansAndDates() {
        assertEquals("Yes", format(field(FieldType.BOOLEAN), FieldValue.Bool(true), Locale.US))
        assertEquals("Mar 5, 2026", format(field(FieldType.DATE), FieldValue.Date(LocalDate.of(2026, 3, 5)), Locale.US))
        assertEquals(
            "Mar 5, 2026, 2:30 PM",
            format(field(FieldType.DATETIME), FieldValue.DateTime(Instant.parse("2026-03-05T14:30:00Z")), Locale.US)
        )
    }

    @Test
    fun phoneNumbersAreInternationalAndKeptLeftToRight() {
        val shown = format(field(FieldType.PHONE_E164), FieldValue.Phone("+4930123456"), Locale.forLanguageTag("ar"))

        assertEquals("+49 30 123456", shown.filterNot { it in BIDI_MARKS })
        assertEquals(true, shown != "+49 30 123456")
    }

    private fun field(type: FieldType) = FieldDefinition(FieldId("f"), TextRes(R.string.form_value_not_set), type)

    private companion object {
        /** Unicode embedding, isolate and mark characters that BidiFormatter may add. */
        val BIDI_MARKS = setOf('‎', '‏', '‪', '‫', '‬', '⁦', '⁧', '⁨', '⁩')
    }
}
