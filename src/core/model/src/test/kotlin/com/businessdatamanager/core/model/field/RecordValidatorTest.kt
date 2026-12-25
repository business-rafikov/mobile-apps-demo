package com.businessdatamanager.core.model.field

import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Currency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordValidatorTest {
    private val validator = RecordValidator(FakePhoneNumbers())
    private val label = TextRes(1)

    private fun field(
        type: FieldType,
        required: Boolean = false,
        constraints: FieldConstraints = FieldConstraints(),
        options: ChoiceOptions? = null,
        currency: CurrencySource? = null
    ) = FieldDefinition(FieldId("f"), label, type, required, constraints, options, currency)

    private fun errors(definition: FieldDefinition, value: FieldValue?, extra: RecordValues = emptyMap()) =
        validator.validateField(definition, extra + listOfNotNull(value?.let { definition.id to it }), "DE", null)

    @Test
    fun missingValueIsOnlyAnErrorWhenRequired() {
        assertEquals(listOf(ValidationError.REQUIRED), errors(field(FieldType.TEXT, required = true), null))
        assertTrue(errors(field(FieldType.TEXT), null).isEmpty())
        assertTrue(errors(field(FieldType.BOOLEAN), null).isEmpty())
        assertEquals(listOf(ValidationError.REQUIRED), errors(field(FieldType.BOOLEAN, required = true), null))
    }

    @Test
    fun wrongValueTypeIsReported() {
        assertEquals(
            listOf(ValidationError.WRONG_VALUE_TYPE),
            errors(field(FieldType.NUMBER), FieldValue.Text.of("12"))
        )
    }

    @Test
    fun textIsStoredNfc() {
        assertEquals("é", FieldValue.Text.of("é").value)
    }

    @Test
    fun textLengthAndMask() {
        val f = field(
            FieldType.TEXT,
            constraints = FieldConstraints(maxLength = 5, inputMask = InputMask(Regex("[0-9]+"), isCode = true))
        )
        assertTrue(errors(f, FieldValue.Text.of("01234")).isEmpty())
        assertEquals(listOf(ValidationError.TOO_LONG), errors(f, FieldValue.Text.of("012345")))
        assertEquals(listOf(ValidationError.MASK_MISMATCH), errors(f, FieldValue.Text.of("12a")))
    }

    @Test
    fun email() {
        val f = field(FieldType.EMAIL)
        assertTrue(errors(f, FieldValue.Text.of("jane@example.com")).isEmpty())
        assertEquals(listOf(ValidationError.INVALID_EMAIL), errors(f, FieldValue.Text.of("jane.example.com")))
    }

    @Test
    fun numberScaleAndRange() {
        val f = field(
            FieldType.NUMBER,
            constraints = FieldConstraints(scale = 3, min = BigDecimal.ZERO, max = BigDecimal("100"))
        )
        assertTrue(errors(f, FieldValue.Decimal(BigDecimal("1.500"))).isEmpty())
        assertTrue(errors(f, FieldValue.Decimal(BigDecimal("1.2500"))).isEmpty())
        assertEquals(listOf(ValidationError.TOO_MANY_DECIMALS), errors(f, FieldValue.Decimal(BigDecimal("1.2345"))))
        assertEquals(listOf(ValidationError.BELOW_MIN), errors(f, FieldValue.Decimal(BigDecimal("-1"))))
        assertEquals(listOf(ValidationError.ABOVE_MAX), errors(f, FieldValue.Decimal(BigDecimal("100.001"))))
    }

    @Test
    fun moneyUsesCurrencyFractionDigits() {
        val currencyField = FieldId("currency")
        val f = field(FieldType.MONEY, currency = CurrencySource.FromField(currencyField))
        val jpy = mapOf(currencyField to FieldValue.Choice("JPY"))
        val bhd = mapOf(currencyField to FieldValue.Choice("BHD"))
        assertEquals(listOf(ValidationError.TOO_MANY_DECIMALS), errors(f, FieldValue.Decimal(BigDecimal("1.5")), jpy))
        assertTrue(errors(f, FieldValue.Decimal(BigDecimal("1.505")), bhd).isEmpty())
        assertEquals(listOf(ValidationError.UNKNOWN_CURRENCY), errors(f, FieldValue.Decimal(BigDecimal.ONE)))
    }

    @Test
    fun moneyWithoutOwnCurrencyUsesTheAppCurrency() {
        val f = field(FieldType.MONEY)
        val value = mapOf(f.id to FieldValue.Decimal(BigDecimal("1.5")))
        assertEquals(
            listOf(ValidationError.TOO_MANY_DECIMALS),
            validator.validateField(f, value, "DE", Currency.getInstance("JPY"))
        )
        assertTrue(validator.validateField(f, value, "DE", Currency.getInstance("EUR")).isEmpty())
        // App currency not set yet.
        assertEquals(listOf(ValidationError.UNKNOWN_CURRENCY), validator.validateField(f, value, "DE", null))
    }

    @Test
    fun dateRangeAndDateTimeByUtcDate() {
        val limits = FieldConstraints(minDate = LocalDate.of(2026, 1, 1), maxDate = LocalDate.of(2026, 12, 31))
        assertEquals(
            listOf(ValidationError.BELOW_MIN),
            errors(field(FieldType.DATE, constraints = limits), FieldValue.Date(LocalDate.of(2025, 12, 31)))
        )
        assertTrue(
            errors(
                field(FieldType.DATETIME, constraints = limits),
                FieldValue.DateTime(Instant.parse("2026-12-31T23:59:59Z"))
            ).isEmpty()
        )
    }

    @Test
    fun choiceOptions() {
        val f = field(FieldType.CHOICE, options = ChoiceOptions.Declared(listOf(ChoiceOption("a", label))))
        assertTrue(errors(f, FieldValue.Choice("a")).isEmpty())
        assertEquals(listOf(ValidationError.UNKNOWN_OPTION), errors(f, FieldValue.Choice("b")))
        val currencies = field(FieldType.CHOICE, options = ChoiceOptions.Currencies)
        assertTrue(errors(currencies, FieldValue.Choice("EUR")).isEmpty())
        assertEquals(listOf(ValidationError.UNKNOWN_OPTION), errors(currencies, FieldValue.Choice("XYZ1")))
    }

    @Test
    fun multiChoiceCounts() {
        val options = ChoiceOptions.Declared(listOf("a", "b", "c").map { ChoiceOption(it, label) })
        val f = field(
            FieldType.MULTI_CHOICE,
            required = true,
            constraints = FieldConstraints(minSelected = 2, maxSelected = 2),
            options = options
        )
        assertTrue(errors(f, FieldValue.MultiChoice(setOf("a", "b"))).isEmpty())
        assertEquals(listOf(ValidationError.REQUIRED), errors(f, FieldValue.MultiChoice(emptySet())))
        assertEquals(listOf(ValidationError.TOO_FEW_SELECTED), errors(f, FieldValue.MultiChoice(setOf("a"))))
        assertEquals(
            listOf(ValidationError.TOO_MANY_SELECTED),
            errors(f, FieldValue.MultiChoice(setOf("a", "b", "c")))
        )
        assertEquals(
            listOf(ValidationError.UNKNOWN_OPTION),
            errors(f, FieldValue.MultiChoice(setOf("a", "x")))
        )
    }

    @Test
    fun phones() {
        assertTrue(errors(field(FieldType.PHONE), FieldValue.Phone("+49 (30) 123-456")).isEmpty())
        assertEquals(listOf(ValidationError.INVALID_PHONE), errors(field(FieldType.PHONE), FieldValue.Phone("call me")))
        assertTrue(errors(field(FieldType.PHONE_E164), FieldValue.Phone("+4930123456")).isEmpty())
        // Not in E.164 form: stored values must already be normalized.
        assertEquals(
            listOf(ValidationError.INVALID_PHONE),
            errors(field(FieldType.PHONE_E164), FieldValue.Phone("030123456"))
        )
    }

    @Test
    fun messengerContactsMustBeNormalized() {
        val f = field(FieldType.MSG_TELEGRAM)
        assertTrue(errors(f, FieldValue.Messenger(MessengerContact(ContactKind.USERNAME, "john_doe"))).isEmpty())
        assertEquals(
            listOf(ValidationError.INVALID_MESSENGER_CONTACT),
            errors(f, FieldValue.Messenger(MessengerContact(ContactKind.USERNAME, "John_Doe")))
        )
    }

    @Test
    fun photoAndAudioHaveNoValueToValidate() {
        assertTrue(errors(field(FieldType.PHOTO, required = true), null).isEmpty())
        assertTrue(errors(field(FieldType.AUDIO, required = true), null).isEmpty())
    }
}
