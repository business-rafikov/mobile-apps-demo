package com.businessdatamanager.core.ui.form

import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.PhoneNumbers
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
import com.businessdatamanager.core.ui.phone.resolve
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale

/** One input read on its own, before the record validator checks the values together. */
internal sealed interface Parsed {
    data object Empty : Parsed

    data class Value(val value: FieldValue) : Parsed

    data class Error(val error: FormError) : Parsed
}

/**
 * Reads one raw [FieldInput] into a canonical value: typed numbers with the formatting locale, phone numbers with the
 * phone input control's rules, messenger contacts with the normalizer, scanned codes from their JSON.
 */
internal class FieldInputParser(private val phones: PhoneNumbers) {
    private val normalizer = MessengerContactNormalizer(phones)

    fun parse(field: FieldDefinition, input: FieldInput, locale: Locale): Parsed = when (input) {
        is FieldInput.Text -> text(field.type, input.text)

        is FieldInput.Number -> number(input.text, locale)

        is FieldInput.Date -> date(input.isoDate)

        is FieldInput.DateTime -> optional(input.epochMillis) { FieldValue.DateTime(Instant.ofEpochMilli(it)) }

        is FieldInput.Choice -> optional(input.key, FieldValue::Choice)

        is FieldInput.MultiChoice -> Parsed.Value(FieldValue.MultiChoice(input.keys))

        is FieldInput.Bool -> optional(input.value, FieldValue::Bool)

        is FieldInput.Phone -> phone(input, FormReader.regionOf(field, locale))

        is FieldInput.Messenger -> messenger(
            requireNotNull(field.type.messenger),
            input,
            FormReader.regionOf(field, locale)
        )

        is FieldInput.Scan -> scan(field.type, input.json)
    }

    private fun text(type: FieldType, raw: String): Parsed = when {
        raw.isBlank() -> Parsed.Empty

        // Stored as entered, but always with ASCII digits (claude/main/localization.md §6).
        type == FieldType.PHONE -> Parsed.Value(FieldValue.Phone(FormReader.asciiDigits(raw.trim())))

        type == FieldType.MULTILINE -> Parsed.Value(FieldValue.Text.of(raw))

        else -> Parsed.Value(FieldValue.Text.of(raw.trim()))
    }

    private fun number(raw: String, locale: Locale): Parsed = if (raw.isBlank()) {
        Parsed.Empty
    } else {
        when (val result = DecimalInputParser(locale).parse(raw)) {
            is DecimalInput.Value -> Parsed.Value(FieldValue.Decimal(result.value))
            DecimalInput.Ambiguous -> Parsed.Error(FormError.AmbiguousNumber)
            DecimalInput.Invalid -> Parsed.Error(FormError.NotANumber)
        }
    }

    private fun <T> optional(value: T?, toValue: (T) -> FieldValue): Parsed =
        value?.let { Parsed.Value(toValue(it)) } ?: Parsed.Empty

    // An unreadable date can only come from a damaged draft; it counts as no value.
    private fun date(iso: String?): Parsed = try {
        optional(iso) { FieldValue.Date(LocalDate.parse(it)) }
    } catch (_: DateTimeParseException) {
        Parsed.Empty
    }

    private fun phone(input: FieldInput.Phone, region: String): Parsed =
        when (val result = phones.resolve(PhoneInputValue(input.text, input.chosenRegion), region)) {
            PhoneResolution.Empty -> Parsed.Empty
            is PhoneResolution.Valid -> Parsed.Value(FieldValue.Phone(result.e164))
            PhoneResolution.Invalid -> Parsed.Error(FormError.Invalid(ValidationError.INVALID_PHONE))
        }

    private fun messenger(service: MessengerService, input: FieldInput.Messenger, region: String): Parsed {
        val empty = input.text.isBlank() && input.workspace.isBlank() && input.messengerName.isBlank()
        // A pasted profile link is read by the normalizer, which also decides between phone number and username.
        val isLink = input.text.contains('/')
        val kind = FormReader.messengerKind(service, input).takeIf { service.acceptsPhone && !isLink }
        val phone = if (kind == ContactKind.PHONE) {
            phones.resolve(PhoneInputValue(input.text, input.chosenRegion), region) as? PhoneResolution.Valid
        } else {
            null
        }
        return when {
            empty -> Parsed.Empty

            kind == ContactKind.PHONE && phone == null ->
                Parsed.Error(FormError.Messenger(MessengerInputError.INVALID_PHONE))

            else -> normalizedMessenger(service, phone?.e164 ?: input.text, kind, region, input)
        }
    }

    private fun normalizedMessenger(
        service: MessengerService,
        identifier: String,
        kind: ContactKind?,
        region: String,
        input: FieldInput.Messenger
    ): Parsed {
        val result = normalizer.normalize(
            service = service,
            input = identifier,
            kindHint = kind,
            defaultRegion = region,
            workspace = input.workspace.takeIf { service == MessengerService.SLACK },
            messengerName = input.messengerName.takeIf { service == MessengerService.GENERAL }
        )
        return when (result) {
            is MessengerInput.Valid -> Parsed.Value(FieldValue.Messenger(result.contact))
            is MessengerInput.Invalid -> Parsed.Error(FormError.Messenger(result.error))
        }
    }

    private fun scan(type: FieldType, json: String?): Parsed {
        val invalid = if (type == FieldType.QR) ValidationError.INVALID_QR else ValidationError.INVALID_BARCODE
        return when {
            json == null -> Parsed.Empty
            else -> ScanJson.decode(json)?.let { Parsed.Value(it) } ?: Parsed.Error(FormError.Invalid(invalid))
        }
    }
}
