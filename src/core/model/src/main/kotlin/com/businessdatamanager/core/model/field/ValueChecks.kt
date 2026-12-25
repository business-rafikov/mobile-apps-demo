package com.businessdatamanager.core.model.field

import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset

/** `TEXT`, `MULTILINE`, `EMAIL`. */
internal object TextChecks : ValueCheck {
    private val EMAIL = Regex("[^@\\s]+@[^@\\s]+")

    override fun check(context: CheckContext, value: FieldValue): List<ValidationError> {
        val text = (value as? FieldValue.Text)?.value ?: return wrongType()
        val definition = context.definition
        return when {
            text.isEmpty() -> if (definition.required) listOf(ValidationError.REQUIRED) else emptyList()
            else -> lengthErrors(text, definition.constraints) + formatErrors(text, definition)
        }
    }

    private fun lengthErrors(text: String, c: FieldConstraints): List<ValidationError> = listOfNotNull(
        ValidationError.TOO_SHORT.takeIf { c.minLength != null && text.length < c.minLength },
        ValidationError.TOO_LONG.takeIf { c.maxLength != null && text.length > c.maxLength }
    )

    private fun formatErrors(text: String, definition: FieldDefinition): List<ValidationError> = listOfNotNull(
        ValidationError.MASK_MISMATCH.takeIf {
            definition.constraints.inputMask?.pattern?.matches(text) == false
        },
        ValidationError.INVALID_EMAIL.takeIf { definition.type == FieldType.EMAIL && !EMAIL.matches(text) }
    )
}

/** `NUMBER`, `PERCENT`, `MONEY` (scale from the currency's fraction digits). */
internal object NumberChecks : ValueCheck {
    override fun check(context: CheckContext, value: FieldValue): List<ValidationError> {
        val number = (value as? FieldValue.Decimal)?.value ?: return wrongType()
        val definition = context.definition
        val c = definition.constraints
        return if (definition.type == FieldType.MONEY) {
            RecordValidator.resolveCurrency(definition.currency, context.values, context.appCurrency)
                ?.let { errors(number, c, it.defaultFractionDigits.coerceAtLeast(0)) }
                ?: listOf(ValidationError.UNKNOWN_CURRENCY)
        } else {
            errors(number, c, c.scale)
        }
    }

    private fun errors(number: BigDecimal, c: FieldConstraints, scale: Int?): List<ValidationError> = listOfNotNull(
        ValidationError.TOO_MANY_DECIMALS.takeIf { scale != null && fractionDigits(number) > scale },
        ValidationError.BELOW_MIN.takeIf { c.min != null && number < c.min },
        ValidationError.ABOVE_MAX.takeIf { c.max != null && number > c.max }
    )

    private fun fractionDigits(number: BigDecimal): Int = number.stripTrailingZeros().scale().coerceAtLeast(0)
}

/** `DATE`, and `DATETIME` compared by its UTC date (the limits are dates). */
internal object DateChecks : ValueCheck {
    override fun check(context: CheckContext, value: FieldValue): List<ValidationError> {
        val date = when (value) {
            is FieldValue.Date -> value.value.takeIf { context.definition.type == FieldType.DATE }

            is FieldValue.DateTime -> value.value.atOffset(ZoneOffset.UTC).toLocalDate()
                .takeIf { context.definition.type == FieldType.DATETIME }

            else -> null
        }
        return date?.let { range(it, context.definition.constraints) } ?: wrongType()
    }

    private fun range(date: LocalDate, c: FieldConstraints): List<ValidationError> = listOfNotNull(
        ValidationError.BELOW_MIN.takeIf { c.minDate != null && date < c.minDate },
        ValidationError.ABOVE_MAX.takeIf { c.maxDate != null && date > c.maxDate }
    )
}

/** `CHOICE`, `MULTI_CHOICE`. */
internal object ChoiceChecks : ValueCheck {
    override fun check(context: CheckContext, value: FieldValue): List<ValidationError> {
        val definition = context.definition
        return when {
            definition.type == FieldType.CHOICE && value is FieldValue.Choice ->
                listOfNotNull(ValidationError.UNKNOWN_OPTION.takeUnless { known(definition, value.key) })

            definition.type == FieldType.MULTI_CHOICE && value is FieldValue.MultiChoice -> multi(
                definition,
                value.keys
            )

            else -> wrongType()
        }
    }

    private fun multi(definition: FieldDefinition, keys: Set<String>): List<ValidationError> {
        val c = definition.constraints
        val min = maxOf(c.minSelected ?: 0, if (definition.required) 1 else 0)
        val tooFew = if (keys.isEmpty()) ValidationError.REQUIRED else ValidationError.TOO_FEW_SELECTED
        return listOfNotNull(
            ValidationError.UNKNOWN_OPTION.takeIf { keys.any { !known(definition, it) } },
            tooFew.takeIf { keys.size < min },
            ValidationError.TOO_MANY_SELECTED.takeIf { c.maxSelected != null && keys.size > c.maxSelected }
        )
    }

    private fun known(definition: FieldDefinition, key: String) = RecordValidator.isKnownOption(definition.options, key)
}

/** `QR` and `BARCODE` (`claude/main/field-types.md`, *Scanned codes*). */
internal object ScanChecks : ValueCheck {
    override fun check(context: CheckContext, value: FieldValue): List<ValidationError> {
        val scan = value as? FieldValue.Scan ?: return wrongType()
        return if (context.definition.type == FieldType.QR) qr(scan) else barcode(scan, context.definition)
    }

    private fun qr(scan: FieldValue.Scan): List<ValidationError> {
        val bytes = scan.bytes
        val valid = scan.format == ScanFormat.QR && scan.text.length in 1..ScanJson.MAX_QR_TEXT_LENGTH &&
            (bytes == null || bytes.size in 1..ScanJson.MAX_QR_BYTES)
        return listOfNotNull(ValidationError.INVALID_QR.takeUnless { valid })
    }

    private fun barcode(scan: FieldValue.Scan, definition: FieldDefinition): List<ValidationError> {
        val allowed = definition.constraints.barcodeFormats ?: ScanFormat.LINEAR
        return when {
            !scan.format.isLinear || scan.bytes != null || scan.text.length !in 1..ScanJson.MAX_LINEAR_TEXT_LENGTH ->
                listOf(ValidationError.INVALID_BARCODE)

            scan.format !in allowed -> listOf(ValidationError.BARCODE_FORMAT_NOT_ALLOWED)

            else -> emptyList()
        }
    }
}
