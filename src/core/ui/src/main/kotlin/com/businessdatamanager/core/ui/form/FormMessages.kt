package com.businessdatamanager.core.ui.form

import android.content.res.Resources
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.ValidationError
import com.businessdatamanager.core.model.field.messenger.MessengerInputError
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The localized inline message for [error] in [field] (`strings_form.xml`), with limits formatted for [locale]. */
fun formErrorMessage(resources: Resources, field: FieldDefinition, error: FormError, locale: Locale): String =
    when (error) {
        FormError.NotANumber -> resources.getString(R.string.form_error_not_a_number)

        FormError.AmbiguousNumber -> resources.getString(
            R.string.form_error_ambiguous_number,
            DecimalFormatSymbols.getInstance(locale).decimalSeparator.toString()
        )

        is FormError.Messenger -> resources.getString(messengerMessage(error.error))

        is FormError.Invalid -> validationMessage(resources, field, error.error, locale)
    }

private fun validationMessage(
    resources: Resources,
    field: FieldDefinition,
    error: ValidationError,
    locale: Locale
): String {
    val c = field.constraints
    val counted = when (error) {
        ValidationError.TOO_SHORT -> R.plurals.form_error_too_short to c.minLength
        ValidationError.TOO_LONG -> R.plurals.form_error_too_long to c.maxLength
        ValidationError.TOO_MANY_DECIMALS -> R.plurals.form_error_too_many_decimals to (c.scale ?: 0)
        ValidationError.TOO_FEW_SELECTED -> R.plurals.form_error_too_few_selected to c.minSelected
        ValidationError.TOO_MANY_SELECTED -> R.plurals.form_error_too_many_selected to c.maxSelected
        else -> null
    }
    return when {
        counted != null -> plural(resources, counted.first, counted.second)

        error == ValidationError.BELOW_MIN ->
            resources.getString(R.string.form_error_below_min, limit(field, locale, min = true))

        error == ValidationError.ABOVE_MAX ->
            resources.getString(R.string.form_error_above_max, limit(field, locale, min = false))

        error == ValidationError.INVALID_PHONE && field.type == FieldType.PHONE ->
            resources.getString(R.string.form_error_phone_characters)

        else -> resources.getString(SIMPLE_MESSAGES.getValue(error))
    }
}

/** Messages without a parameter. */
private val SIMPLE_MESSAGES = mapOf(
    ValidationError.REQUIRED to R.string.form_error_required,
    ValidationError.MASK_MISMATCH to R.string.form_error_format,
    ValidationError.INVALID_PHONE to R.string.form_phone_error_invalid,
    ValidationError.INVALID_EMAIL to R.string.form_error_email,
    ValidationError.INVALID_MESSENGER_CONTACT to R.string.form_error_messenger_username,
    ValidationError.UNKNOWN_CURRENCY to R.string.form_error_no_currency,
    ValidationError.INVALID_QR to R.string.form_error_scan,
    ValidationError.INVALID_BARCODE to R.string.form_error_scan,
    ValidationError.BARCODE_FORMAT_NOT_ALLOWED to R.string.form_error_scan,
    // Can only come from damaged data, never from the controls.
    ValidationError.WRONG_VALUE_TYPE to R.string.form_error_value,
    ValidationError.UNKNOWN_OPTION to R.string.form_error_value
)

private fun messengerMessage(error: MessengerInputError): Int = when (error) {
    MessengerInputError.EMPTY -> R.string.form_error_required
    MessengerInputError.PHONE_NOT_SUPPORTED -> R.string.form_error_messenger_no_phone
    MessengerInputError.INVALID_PHONE -> R.string.form_phone_error_invalid
    MessengerInputError.INVALID_USERNAME -> R.string.form_error_messenger_username
    MessengerInputError.INVALID_LINK -> R.string.form_error_messenger_link
    MessengerInputError.INVALID_WORKSPACE -> R.string.form_error_messenger_workspace
    MessengerInputError.INVALID_MESSENGER_NAME -> R.string.form_error_messenger_name
}

private fun plural(resources: Resources, id: Int, count: Int?): String {
    val n = count ?: 0
    return resources.getQuantityString(id, n, n)
}

/** The minimum or maximum of a number or date field, formatted for display. */
private fun limit(field: FieldDefinition, locale: Locale, min: Boolean): String {
    val c = field.constraints
    val date: LocalDate? = if (min) c.minDate else c.maxDate
    val number: BigDecimal? = if (min) c.min else c.max
    return when {
        date != null -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)

        number != null -> NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = MAX_SHOWN_DECIMALS }
            .format(number)

        else -> ""
    }
}

private const val MAX_SHOWN_DECIMALS = 20
