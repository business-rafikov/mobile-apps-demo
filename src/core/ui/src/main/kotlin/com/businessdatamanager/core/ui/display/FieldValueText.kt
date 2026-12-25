package com.businessdatamanager.core.ui.display

import android.content.res.Resources
import android.icu.text.ListFormatter
import android.text.BidiFormatter
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.CalcResult
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.RecordValidator
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.ui.form.FormEnvironment
import java.math.BigDecimal
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency

/**
 * Saved field values as the list and detail screens show them (`claude/main/field-types.md`,
 * `claude/main/localization.md` §5, §6): numbers, money, percentages and dates in the formatting locale, option
 * labels, phone numbers in international format, and left-to-right values (phone numbers, emails, codes) wrapped so
 * they stay intact in right-to-left text.
 */
class FieldValueText(
    private val resources: Resources,
    private val phones: PhoneNumbers,
    private val environment: FormEnvironment,
    private val zone: ZoneId
) {
    private val locale = environment.locale
    private val bidi = BidiFormatter.getInstance(locale)
    private val numbers = NumberText(locale)
    private val list = ListFormatter.getInstance(locale)

    /** The shown text of [value] of [field]; [values] are the record's other values (a currency field). */
    fun format(field: FieldDefinition, value: FieldValue, values: RecordValues): String = when (value) {
        is FieldValue.Text -> text(field, value.value)

        is FieldValue.Decimal -> decimal(field, value.value, values)

        is FieldValue.Date -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            .format(value.value)

        is FieldValue.DateTime -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale).format(value.value.atZone(zone))

        is FieldValue.Choice -> choice(field, value.key)

        is FieldValue.MultiChoice -> list.format(declaredOrder(field, value.keys).map { choice(field, it) })

        is FieldValue.Bool -> resources.getString(
            if (value.value) R.string.form_boolean_yes else R.string.form_boolean_no
        )

        is FieldValue.Phone -> phone(field, value.value)

        is FieldValue.Messenger -> messenger(value.contact)

        is FieldValue.Scan -> bidi.unicodeWrap(value.text)
    }

    /** The shown [result] of [calculation]; at least the declared decimals, and never rounded here. */
    fun format(calculation: Calculation, result: CalcResult): String = when (result) {
        CalcResult.Empty -> notSet()

        is CalcResult.Error -> resources.getString(
            when (result.code) {
                CalcErrorCode.DIVISION_BY_ZERO -> R.string.calculation_error_division_by_zero
                CalcErrorCode.OVERFLOW -> R.string.calculation_error_overflow
                CalcErrorCode.INVALID_INPUT -> R.string.calculation_error_invalid_input
            }
        )

        is CalcResult.Value -> when (val type = calculation.outputType) {
            is CalcOutputType.Number -> numbers.plain(result.value.withDecimals(type.scale))

            is CalcOutputType.Percent -> numbers.percent(result.value.withDecimals(type.scale))

            is CalcOutputType.Money -> {
                val currency = result.currencyCode?.let(Currency::getInstance) ?: environment.appCurrency
                if (currency == null) numbers.plain(result.value) else numbers.money(result.value, currency)
            }
        }
    }

    private fun BigDecimal.withDecimals(decimals: Int) = setScale(maxOf(scale(), decimals))

    /** "Not set", for a field without a value. */
    fun notSet(): String = resources.getString(R.string.form_value_not_set)

    /** Emails and codes are left-to-right values. */
    private fun text(field: FieldDefinition, value: String): String = if (field.type == FieldType.EMAIL ||
        field.constraints.inputMask?.isCode == true
    ) {
        bidi.unicodeWrap(value)
    } else {
        value
    }

    private fun phone(field: FieldDefinition, value: String): String =
        bidi.unicodeWrap(if (field.type == FieldType.PHONE_E164) phones.formatInternational(value) else value)

    private fun messenger(contact: MessengerContact): String {
        val identifier = if (contact.kind == ContactKind.PHONE) {
            phones.formatInternational(contact.identifier)
        } else {
            contact.identifier
        }
        return list.format(listOfNotNull(contact.messengerName, contact.workspace, bidi.unicodeWrap(identifier)))
    }

    private fun decimal(field: FieldDefinition, value: BigDecimal, values: RecordValues): String = when (field.type) {
        FieldType.MONEY -> {
            val currency = RecordValidator.resolveCurrency(field.currency, values, environment.appCurrency)
            if (currency == null) numbers.plain(value) else numbers.money(value, currency)
        }

        FieldType.PERCENT -> numbers.percent(value)

        else -> numbers.plain(value) + field.unit?.let { " " + resources.getString(it.resId) }.orEmpty()
    }

    private fun choice(field: FieldDefinition, key: String): String = when (val options = field.options) {
        is ChoiceOptions.Declared -> options.options.firstOrNull { it.key == key }?.let {
            resources.getString(it.label.resId)
        } ?: key

        ChoiceOptions.Currencies -> runCatching { Currency.getInstance(key) }.getOrNull()?.let {
            resources.getString(R.string.form_currency_value, it.getDisplayName(locale), it.currencyCode)
        } ?: key

        null -> key
    }

    private fun declaredOrder(field: FieldDefinition, keys: Set<String>): List<String> =
        (field.options as? ChoiceOptions.Declared)?.options?.map { it.key }?.filter { it in keys } ?: keys.sorted()
}
