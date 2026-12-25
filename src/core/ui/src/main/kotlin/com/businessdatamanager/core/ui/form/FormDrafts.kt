package com.businessdatamanager.core.ui.form

import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.ui.input.DecimalInput
import com.businessdatamanager.core.ui.input.DecimalInputParser
import com.businessdatamanager.core.ui.phone.PhoneInputValue
import com.businessdatamanager.core.ui.phone.PhoneResolution
import com.businessdatamanager.core.ui.phone.resolve
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The form inputs as stored in a draft (`claude/data/common-db.md`, `drafts`): canonical, never locale-formatted, so a
 * draft reads the same after the app language or the region changed. A readable number is stored in plain notation
 * with `.`, a valid phone number in E.164; text that cannot be read yet is kept as typed, so no entry is lost.
 */
class FormDrafts(private val reader: FormReader, private val phones: PhoneNumbers) {
    fun encode(inputs: Map<FieldId, FieldInput>, locale: Locale): String = FormInputsCodec.encode(
        reader.inputFields.associate { field ->
            field.id to canonical(field, inputs[field.id] ?: FormReader.emptyInput(field.type), locale)
        }
    )

    fun decode(json: String, locale: Locale): Map<FieldId, FieldInput> =
        FormInputsCodec.decode(json, reader).mapValues { (_, input) -> localized(input, locale) }

    private fun canonical(field: FieldDefinition, input: FieldInput, locale: Locale): FieldInput {
        val region = FormReader.regionOf(field, locale)
        return when (input) {
            is FieldInput.Number -> (DecimalInputParser(locale).parse(input.text) as? DecimalInput.Value)
                ?.let { FieldInput.Number(it.value.toPlainString(), canonical = true) } ?: input

            is FieldInput.Phone -> e164(input.text, input.chosenRegion, region)
                ?.let { FieldInput.Phone(it) } ?: input

            is FieldInput.Messenger -> if (FormReader.messengerKind(requireNotNull(field.type.messenger), input) ==
                ContactKind.PHONE
            ) {
                e164(input.text, input.chosenRegion, region)?.let { input.copy(text = it, chosenRegion = null) }
                    ?: input
            } else {
                input
            }

            else -> input
        }
    }

    private fun e164(text: String, chosenRegion: String?, region: String): String? =
        (phones.resolve(PhoneInputValue(text, chosenRegion), region) as? PhoneResolution.Valid)?.e164

    private fun localized(input: FieldInput, locale: Locale): FieldInput =
        if (input is FieldInput.Number && input.canonical) {
            val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
            val plain = input.text.toBigDecimalOrNull()?.let(BigDecimal::toPlainString)
            plain?.let { FieldInput.Number(it.replace('.', separator)) } ?: FieldInput.Number()
        } else {
            input
        }
}
