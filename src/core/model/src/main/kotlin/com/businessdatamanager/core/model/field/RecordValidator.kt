package com.businessdatamanager.core.model.field

import java.util.Currency

/** A validation problem of one field. The UI maps each code to a localized message (`strings_form.xml`). */
enum class ValidationError {
    REQUIRED,
    WRONG_VALUE_TYPE,
    TOO_SHORT,
    TOO_LONG,
    MASK_MISMATCH,
    TOO_MANY_DECIMALS,
    BELOW_MIN,
    ABOVE_MAX,
    UNKNOWN_OPTION,
    TOO_FEW_SELECTED,
    TOO_MANY_SELECTED,
    INVALID_PHONE,
    INVALID_EMAIL,
    INVALID_MESSENGER_CONTACT,
    UNKNOWN_CURRENCY,
    INVALID_QR,
    INVALID_BARCODE,
    BARCODE_FORMAT_NOT_ALLOWED
}

/** What a value check needs besides the value itself. */
internal data class CheckContext(
    val definition: FieldDefinition,
    val values: RecordValues,
    val region: String,
    val appCurrency: Currency?
)

/** The checks of one group of field types. */
internal fun interface ValueCheck {
    fun check(context: CheckContext, value: FieldValue): List<ValidationError>
}

/**
 * Validates canonical record values against their field definitions, per `claude/main/field-types.md`.
 * Parsing user input (locale-aware numbers, dates) happens before, in the UI. `PHOTO` and `AUDIO` counts are
 * enforced by the photo and audio services (`claude/features/capture.md`), not here.
 */
class RecordValidator(phoneNumbers: PhoneNumbers) {
    private val contactChecks = ContactChecks(phoneNumbers)

    /**
     * @param fallbackRegion region of the formatting locale, for phone fields without
     *   [FieldConstraints.phoneDefaultRegion]
     * @param appCurrency the app currency setting, for `MONEY` fields without their own currency; `null` = not set
     * @return the fields with problems; empty when the record is valid
     */
    fun validate(
        fields: List<FieldDefinition>,
        values: RecordValues,
        fallbackRegion: String,
        appCurrency: Currency?
    ): Map<FieldId, List<ValidationError>> = fields
        .associate { it.id to validateField(it, values, fallbackRegion, appCurrency) }
        .filterValues { it.isNotEmpty() }

    fun validateField(
        definition: FieldDefinition,
        values: RecordValues,
        fallbackRegion: String,
        appCurrency: Currency?
    ): List<ValidationError> {
        val value = values[definition.id]
        val region = definition.constraints.phoneDefaultRegion ?: fallbackRegion
        return when {
            !definition.type.storesValue -> emptyList()
            value == null -> if (definition.required) listOf(ValidationError.REQUIRED) else emptyList()
            else -> checkFor(definition.type).check(CheckContext(definition, values, region, appCurrency), value)
        }
    }

    private fun checkFor(type: FieldType): ValueCheck = when (type) {
        FieldType.TEXT, FieldType.MULTILINE, FieldType.EMAIL -> TextChecks
        FieldType.NUMBER, FieldType.PERCENT, FieldType.MONEY -> NumberChecks
        FieldType.DATE, FieldType.DATETIME -> DateChecks
        FieldType.CHOICE, FieldType.MULTI_CHOICE -> ChoiceChecks
        FieldType.BOOLEAN -> ValueCheck { _, value -> if (value is FieldValue.Bool) emptyList() else wrongType() }
        FieldType.PHOTO, FieldType.AUDIO -> ValueCheck { _, _ -> emptyList() }
        FieldType.QR, FieldType.BARCODE -> ScanChecks
        else -> contactChecks // PHONE, PHONE_E164, MSG_*
    }

    companion object {
        /**
         * The currency of a `MONEY` value: [appCurrency] when [source] is `null`, otherwise the field's own currency;
         * `null` when it is missing or not a valid ISO 4217 code.
         */
        fun resolveCurrency(source: CurrencySource?, values: RecordValues, appCurrency: Currency?): Currency? {
            val code = when (source) {
                is CurrencySource.Fixed -> source.isoCode
                is CurrencySource.FromField -> (values[source.fieldId] as? FieldValue.Choice)?.key
                null -> return appCurrency
            }
            return runCatching { Currency.getInstance(code) }.getOrNull()
        }

        /** Whether [key] is a valid option of [options]. */
        fun isKnownOption(options: ChoiceOptions?, key: String): Boolean = when (options) {
            is ChoiceOptions.Declared -> options.options.any { it.key == key }
            ChoiceOptions.Currencies -> runCatching { Currency.getInstance(key) }.isSuccess
            null -> false
        }
    }
}

internal fun wrongType() = listOf(ValidationError.WRONG_VALUE_TYPE)
