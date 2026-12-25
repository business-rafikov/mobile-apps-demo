package com.businessdatamanager.core.ui.form

import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.RecordValidator
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.model.field.ValidationError
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContactNormalizer
import com.businessdatamanager.core.model.field.messenger.MessengerInput
import com.businessdatamanager.core.model.field.messenger.MessengerInputError
import com.businessdatamanager.core.model.field.messenger.MessengerService
import com.businessdatamanager.core.ui.input.DecimalInput
import com.businessdatamanager.core.ui.input.DecimalInputParser
import com.businessdatamanager.core.ui.phone.PhoneInputValue
import com.businessdatamanager.core.ui.phone.PhoneResolution
import com.businessdatamanager.core.ui.phone.phoneDefaultRegion
import com.businessdatamanager.core.ui.phone.resolve
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Currency
import java.util.Locale

/** Why a field cannot be saved; mapped to a localized message by [formErrorMessage]. */
sealed interface FormError {
    data class Invalid(val error: ValidationError) : FormError

    data object NotANumber : FormError

    /** The typed number could be read in two ways (`claude/main/localization.md` §6). */
    data object AmbiguousNumber : FormError

    data class Messenger(val error: MessengerInputError) : FormError
}

/** The formatting locale and the app currency (Settings → General → Currency; `null` = not set). */
data class FormEnvironment(val locale: Locale, val appCurrency: Currency?)

/** The canonical values of the readable fields, and the first error of every field that has one. */
data class FormReading(val values: RecordValues, val errors: Map<FieldId, FormError>) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * Reads the raw inputs of a generated form into canonical values (`claude/main/field-types.md`) and validates them with
 * [RecordValidator]. Empty optional fields have no value; `MULTI_CHOICE` always has one (an empty set).
 */
class FormReader(private val fields: List<FieldDefinition>, private val phones: PhoneNumbers) {
    private val validator = RecordValidator(phones)
    private val parser = FieldInputParser(phones)

    /** The fields that have an input in the form, in form order (`PHOTO` and `AUDIO` are handled separately). */
    val inputFields: List<FieldDefinition> = fields.filter { it.type.storesValue }

    fun emptyInputs(): Map<FieldId, FieldInput> = inputFields.associate { it.id to emptyInput(it.type) }

    /** The inputs showing saved [values], e.g., when a draft is resumed or a record is edited. */
    fun inputsOf(values: RecordValues, locale: Locale): Map<FieldId, FieldInput> = inputFields.associate { field ->
        field.id to (values[field.id]?.let { toInput(field, it, locale) } ?: emptyInput(field.type))
    }

    fun read(inputs: Map<FieldId, FieldInput>, environment: FormEnvironment): FormReading {
        val parsed = inputFields.associate { field ->
            field.id to parser.parse(field, inputs[field.id] ?: emptyInput(field.type), environment.locale)
        }
        val values = parsed.mapNotNull { (id, result) -> (result as? Parsed.Value)?.value?.let { id to it } }.toMap()
        val parseErrors = parsed.mapNotNull { (id, result) ->
            (result as? Parsed.Error)?.let { id to it.error }
        }.toMap()
        val validation = validator.validate(
            fields = inputFields.filterNot { it.id in parseErrors },
            values = values,
            fallbackRegion = fallbackRegion(environment.locale),
            appCurrency = environment.appCurrency
        ).mapValues { (_, errors) -> FormError.Invalid(errors.first()) }
        val errors = parseErrors + validation
        val canonical = values.filterKeys { it !in errors }
            .mapValues { (id, value) -> withScale(field(id), value, canonicalValues = values, environment) }
        return FormReading(canonical, errors)
    }

    private fun field(id: FieldId) = inputFields.first { it.id == id }

    /** `NUMBER` and `PERCENT` get the field's scale, `MONEY` its currency's fraction digits (after validation). */
    private fun withScale(
        field: FieldDefinition,
        value: FieldValue,
        canonicalValues: RecordValues,
        environment: FormEnvironment
    ): FieldValue {
        val decimal = (value as? FieldValue.Decimal)?.value ?: return value
        val scale = when (field.type) {
            FieldType.MONEY -> RecordValidator.resolveCurrency(field.currency, canonicalValues, environment.appCurrency)
                ?.defaultFractionDigits?.coerceAtLeast(0)

            else -> field.constraints.scale
        }
        // Validation already rejected more decimals than the scale, so no digit is ever rounded away.
        return scale?.let { FieldValue.Decimal(decimal.setScale(it, RoundingMode.UNNECESSARY)) } ?: value
    }

    private fun toInput(field: FieldDefinition, value: FieldValue, locale: Locale): FieldInput = when (value) {
        is FieldValue.Text -> FieldInput.Text(value.value)

        is FieldValue.Decimal -> FieldInput.Number(plainNumber(value.value, locale))

        is FieldValue.Date -> FieldInput.Date(value.value.toString())

        is FieldValue.DateTime -> FieldInput.DateTime(value.value.toEpochMilli())

        is FieldValue.Choice -> FieldInput.Choice(value.key)

        is FieldValue.MultiChoice -> FieldInput.MultiChoice(value.keys)

        is FieldValue.Bool -> FieldInput.Bool(value.value)

        is FieldValue.Phone -> if (field.type == FieldType.PHONE_E164) {
            FieldInput.Phone(phones.formatInternational(value.value))
        } else {
            FieldInput.Text(value.value)
        }

        is FieldValue.Messenger -> value.contact.let { contact ->
            val phone = contact.kind == ContactKind.PHONE
            FieldInput.Messenger(
                text = if (phone) phones.formatInternational(contact.identifier) else contact.identifier,
                kind = contact.kind.name,
                workspace = contact.workspace.orEmpty(),
                messengerName = contact.messengerName.orEmpty()
            )
        }

        is FieldValue.Scan -> FieldInput.Scan(ScanJson.encode(value))
    }

    companion object {
        fun emptyInput(type: FieldType): FieldInput = when (type) {
            FieldType.NUMBER, FieldType.MONEY, FieldType.PERCENT -> FieldInput.Number()
            FieldType.DATE -> FieldInput.Date()
            FieldType.DATETIME -> FieldInput.DateTime()
            FieldType.CHOICE -> FieldInput.Choice()
            FieldType.MULTI_CHOICE -> FieldInput.MultiChoice()
            FieldType.BOOLEAN -> FieldInput.Bool()
            FieldType.PHONE_E164 -> FieldInput.Phone()
            FieldType.QR, FieldType.BARCODE -> FieldInput.Scan()
            else -> if (type.messenger != null) FieldInput.Messenger() else FieldInput.Text()
        }

        /** The Phone number / Username choice in effect: the user's, else `+` means a phone number. */
        fun messengerKind(service: MessengerService, input: FieldInput.Messenger): ContactKind {
            val chosen = input.kind?.let { name -> ContactKind.entries.firstOrNull { it.name == name } }
            return when {
                !service.acceptsPhone -> ContactKind.USERNAME
                chosen != null -> chosen
                input.text.trimStart().startsWith('+') -> ContactKind.PHONE
                else -> ContactKind.USERNAME
            }
        }

        fun regionOf(field: FieldDefinition, locale: Locale): String =
            phoneDefaultRegion(field.constraints.phoneDefaultRegion, locale)

        private fun fallbackRegion(locale: Locale): String = phoneDefaultRegion(null, locale)

        internal fun asciiDigits(text: String): String = text.map {
            if (it.isDigit()) Character.forDigit(Character.digit(it, RADIX), RADIX) else it
        }.joinToString("")

        /** Plain notation with the locale's decimal separator and ASCII digits, as the parser reads it back. */
        private fun plainNumber(value: BigDecimal, locale: Locale): String =
            value.toPlainString().replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)

        private const val RADIX = 10
    }
}
