package com.businessdatamanager.core.ui.form

import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.ScanFormat
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.model.field.ValidationError
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.field.messenger.MessengerInputError
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reading form inputs into canonical values (claude/main/field-types.md, claude/main/localization.md §6). */
@RunWith(RobolectricTestRunner::class)
class FormReaderTest {
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val reader = FormReader(FIELDS, phones)
    private val german = FormEnvironment(Locale.GERMANY, Currency.getInstance("EUR"))

    private fun read(vararg inputs: Pair<FieldId, FieldInput>, environment: FormEnvironment = german) =
        reader.read(reader.emptyInputs() + inputs.toMap() + (TITLE to FieldInput.Text("Title")), environment)

    @Test
    fun emptyFormReportsOnlyTheRequiredField() {
        val reading = reader.read(reader.emptyInputs(), german)

        assertEquals(mapOf(TITLE to FormError.Invalid(ValidationError.REQUIRED)), reading.errors)
        assertEquals(mapOf(TAGS to FieldValue.MultiChoice(emptySet())), reading.values)
    }

    @Test
    fun textIsTrimmedAndNormalized() {
        val reading = reader.read(mapOf(TITLE to FieldInput.Text("  Cafe\u0301 ")), german)

        assertEquals(FieldValue.Text.of("Caf\u00E9"), reading.values[TITLE])
    }

    @Test
    fun numbersUseTheLocaleAndGetTheFieldScale() {
        val reading = read(RATE to FieldInput.Number("19,5"))

        assertEquals(FieldValue.Decimal(BigDecimal("19.50")), reading.values[RATE])
    }

    @Test
    fun moneyGetsTheCurrencyFractionDigits() {
        val yen = FormEnvironment(Locale.JAPAN, Currency.getInstance("JPY"))

        assertEquals(
            FieldValue.Decimal(BigDecimal("1200")),
            read(PRICE to FieldInput.Number("1200"), environment = yen).values[PRICE]
        )
        assertEquals(
            FormError.Invalid(ValidationError.TOO_MANY_DECIMALS),
            read(PRICE to FieldInput.Number("1200.5"), environment = yen).errors[PRICE]
        )
    }

    @Test
    fun moneyWithoutCurrencyIsReported() {
        val noCurrency = FormEnvironment(Locale.GERMANY, appCurrency = null)

        assertEquals(
            FormError.Invalid(ValidationError.UNKNOWN_CURRENCY),
            read(PRICE to FieldInput.Number("3"), environment = noCurrency).errors[PRICE]
        )
    }

    @Test
    fun numberErrors() {
        assertEquals(FormError.NotANumber, read(RATE to FieldInput.Number("abc")).errors[RATE])
        assertEquals(
            FormError.Invalid(ValidationError.ABOVE_MAX),
            read(RATE to FieldInput.Number("100,5")).errors[RATE]
        )
    }

    @Test
    fun ambiguousNumberInFrench() {
        val french = FormEnvironment(Locale.FRANCE, Currency.getInstance("EUR"))

        assertEquals(
            FormError.AmbiguousNumber,
            read(RATE to FieldInput.Number("1.234"), environment = french).errors[RATE]
        )
    }

    @Test
    fun phoneE164() {
        assertEquals(FieldValue.Phone("+4930123456"), read(MOBILE to FieldInput.Phone("030 123456")).values[MOBILE])
        assertEquals(
            FormError.Invalid(ValidationError.INVALID_PHONE),
            read(MOBILE to FieldInput.Phone("12")).errors[MOBILE]
        )
    }

    @Test
    fun phoneAsEnteredGetsAsciiDigits() {
        assertEquals(FieldValue.Phone("+49 30"), read(FAX to FieldInput.Text("+\u0664\u0669 \u0663\u0660")).values[FAX])
    }

    @Test
    fun messengerByUsernameAndByPhone() {
        assertEquals(
            FieldValue.Messenger(MessengerContact(ContactKind.USERNAME, "john_doe")),
            read(TELEGRAM to FieldInput.Messenger("@John_Doe")).values[TELEGRAM]
        )
        assertEquals(
            FieldValue.Messenger(MessengerContact(ContactKind.PHONE, "+4930123456")),
            read(TELEGRAM to FieldInput.Messenger("030 123456", kind = ContactKind.PHONE.name)).values[TELEGRAM]
        )
        assertEquals(
            FormError.Messenger(MessengerInputError.INVALID_PHONE),
            read(TELEGRAM to FieldInput.Messenger("+12", kind = null)).errors[TELEGRAM]
        )
    }

    @Test
    fun messengerProfileLinks() {
        assertEquals(
            FieldValue.Messenger(MessengerContact(ContactKind.USERNAME, "john_doe")),
            read(
                TELEGRAM to FieldInput.Messenger("https://t.me/john_doe", kind = ContactKind.PHONE.name)
            ).values[TELEGRAM]
        )
    }

    @Test
    fun choicesDatesAndBooleans() {
        val reading = read(
            STATUS to FieldInput.Choice("open"),
            DUE to FieldInput.Date("2026-10-06"),
            DONE to FieldInput.Bool(false)
        )

        assertEquals(FieldValue.Choice("open"), reading.values[STATUS])
        assertEquals(FieldValue.Date(LocalDate.of(2026, 10, 6)), reading.values[DUE])
        assertEquals(FieldValue.Bool(false), reading.values[DONE])
    }

    @Test
    fun scannedCodes() {
        val code = ScanJson.encode(FieldValue.Scan(ScanFormat.EAN_13, "4006381333931"))

        assertEquals(
            FieldValue.Scan(ScanFormat.EAN_13, "4006381333931"),
            read(CODE to FieldInput.Scan(code)).values[CODE]
        )
        assertEquals(
            FormError.Invalid(ValidationError.INVALID_BARCODE),
            read(CODE to FieldInput.Scan("{}")).errors[CODE]
        )
    }

    @Test
    fun savedValuesRoundTripThroughTheInputs() {
        val first = read(
            RATE to FieldInput.Number("19,5"),
            MOBILE to FieldInput.Phone("+49 30 123456"),
            TELEGRAM to FieldInput.Messenger("+49 30 123456"),
            DUE to FieldInput.Date("2026-10-06")
        )
        assertTrue(first.isValid)

        val again = reader.read(reader.inputsOf(first.values, Locale.GERMANY), german)

        assertEquals(first.values, again.values)
    }

    @Test
    fun codecKeepsInputsAndDropsUnknownOrMismatchedOnes() {
        val inputs = mapOf(
            TITLE to FieldInput.Text("A"),
            RATE to FieldInput.Number("1,5"),
            DUE to FieldInput.Date("2026-01-02")
        )
        val encoded = FormInputsCodec.encode(inputs)

        assertEquals(inputs, FormInputsCodec.decode(encoded, reader))
        val tampered = encoded.replace(
            "\"rate\"",
            "\"title2\""
        ).replace("\"due\":{\"kind\":\"date\"", "\"due\":{\"kind\":\"text\"")
        assertEquals(mapOf(TITLE to FieldInput.Text("A")), FormInputsCodec.decode(tampered, reader))
        assertEquals(emptyMap<FieldId, FieldInput>(), FormInputsCodec.decode("not json", reader))
    }

    @Test
    fun mediaFieldsHaveNoInput() {
        assertFalse(PHOTOS in reader.emptyInputs())
        assertNull(reader.read(reader.emptyInputs(), german).errors[PHOTOS])
    }

    private companion object {
        val TITLE = FieldId("title")
        val RATE = FieldId("rate")
        val PRICE = FieldId("price")
        val MOBILE = FieldId("mobile")
        val FAX = FieldId("fax")
        val TELEGRAM = FieldId("telegram")
        val STATUS = FieldId("status")
        val TAGS = FieldId("tags")
        val DUE = FieldId("due")
        val DONE = FieldId("done")
        val CODE = FieldId("code")
        val PHOTOS = FieldId("photos")
        val LABEL = TextRes(1)

        fun field(id: FieldId, type: FieldType, constraints: FieldConstraints = FieldConstraints()) =
            FieldDefinition(id = id, label = LABEL, type = type, constraints = constraints)

        val FIELDS = listOf(
            field(TITLE, FieldType.TEXT).copy(required = true),
            field(RATE, FieldType.PERCENT, FieldConstraints(scale = 2, min = BigDecimal.ZERO, max = BigDecimal(100))),
            field(PRICE, FieldType.MONEY),
            field(MOBILE, FieldType.PHONE_E164),
            field(FAX, FieldType.PHONE),
            field(TELEGRAM, FieldType.MSG_TELEGRAM),
            field(STATUS, FieldType.CHOICE).copy(
                options = ChoiceOptions.Declared(listOf(ChoiceOption("open", LABEL), ChoiceOption("closed", LABEL)))
            ),
            field(
                TAGS,
                FieldType.MULTI_CHOICE
            ).copy(options = ChoiceOptions.Declared(listOf(ChoiceOption("a", LABEL)))),
            field(DUE, FieldType.DATE),
            field(DONE, FieldType.BOOLEAN),
            field(CODE, FieldType.BARCODE),
            field(PHOTOS, FieldType.PHOTO)
        )
    }
}
