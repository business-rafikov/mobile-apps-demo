package com.businessdatamanager.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.RecordValidator
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.ValidationError
import com.businessdatamanager.core.model.field.messenger.MessengerInputError
import com.businessdatamanager.core.ui.phone.PhoneInputField
import com.businessdatamanager.core.ui.phone.PhoneInputValue
import com.businessdatamanager.core.ui.phone.PhoneSupport
import java.text.DecimalFormatSymbols

/**
 * A form generated from the domain's field definitions, in form order: one control per field type
 * (`claude/main/field-types.md`). `PHOTO` and `AUDIO` fields are drawn by [mediaField], since their files are not
 * form inputs. Picker-type controls count as left as soon as they change. Without [onReadScan], scanned codes can only
 * be shown and cleared.
 */
@Composable
fun GeneratedForm(
    fields: List<FieldDefinition>,
    state: FormUiState,
    environment: FormEnvironment,
    phoneSupport: PhoneSupport,
    enabled: Boolean,
    onInputChange: (FieldId, FieldInput) -> Unit,
    onBlur: (FieldId) -> Unit,
    onReadScan: ((FieldId) -> Unit)?,
    modifier: Modifier = Modifier,
    mediaField: @Composable (FieldDefinition) -> Unit = {}
) {
    val resources = LocalResources.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        fields.forEach { field ->
            if (field.type.storesValue) {
                val formError = state.errors[field.id]
                val slot = FieldSlot(
                    field = field,
                    formError = formError,
                    error = formError?.let { formErrorMessage(resources, field, it, environment.locale) },
                    enabled = enabled,
                    change = { onInputChange(field.id, it) },
                    blur = { onBlur(field.id) }
                )
                FormField(
                    slot,
                    state.inputs[field.id] ?: FormReader.emptyInput(field.type),
                    state,
                    environment,
                    phoneSupport,
                    onReadScan
                )
            } else {
                mediaField(field)
            }
        }
    }
}

/** One field of the form with its shown error and callbacks. */
private class FieldSlot(
    val field: FieldDefinition,
    val formError: FormError?,
    val error: String?,
    val enabled: Boolean,
    val change: (FieldInput) -> Unit,
    val blur: () -> Unit
) {
    /** Picker-type controls count as left as soon as they change. */
    val changeAndLeave: (FieldInput) -> Unit = {
        change(it)
        blur()
    }
}

@Composable
private fun FormField(
    slot: FieldSlot,
    input: FieldInput,
    state: FormUiState,
    environment: FormEnvironment,
    phoneSupport: PhoneSupport,
    onReadScan: ((FieldId) -> Unit)?
) {
    val field = slot.field
    when (input) {
        is FieldInput.Text -> TextInputField(field, input, slot.error, slot.enabled, slot.change, slot.blur)

        is FieldInput.Number -> NumberInputField(
            field,
            input,
            suffix(field, state.values, environment),
            slot.error,
            slot.enabled,
            slot.change,
            slot.blur
        )

        is FieldInput.Date -> DateInputField(field, input, slot.error, slot.enabled, slot.changeAndLeave)

        is FieldInput.DateTime -> DateTimeInputField(field, input, slot.error, slot.enabled, slot.changeAndLeave)

        is FieldInput.Choice ->
            ChoiceInputField(field, input, slot.error, slot.enabled, phoneSupport.foldDiacritics, slot.changeAndLeave)

        is FieldInput.MultiChoice -> MultiChoiceInputField(field, input, slot.error, slot.enabled, slot.changeAndLeave)

        is FieldInput.Bool -> BooleanInputField(field, input, slot.error, slot.enabled, slot.changeAndLeave)

        else -> ContactOrCodeField(slot, input, environment, phoneSupport, onReadScan)
    }
}

/** Phone numbers, messenger contacts and scanned codes. */
@Composable
private fun ContactOrCodeField(
    slot: FieldSlot,
    input: FieldInput,
    environment: FormEnvironment,
    phoneSupport: PhoneSupport,
    onReadScan: ((FieldId) -> Unit)?
) {
    val field = slot.field
    val region = FormReader.regionOf(field, environment.locale)
    when (input) {
        is FieldInput.Phone -> PhoneInputField(
            value = PhoneInputValue(input.text, input.chosenRegion),
            onValueChange = { slot.change(FieldInput.Phone(it.text, it.chosenRegion)) },
            label = fieldLabel(field),
            error = slot.error,
            showCountry = input.chosenRegion != null || slot.formError.isInvalidPhone(),
            defaultRegion = region,
            support = phoneSupport,
            enabled = slot.enabled,
            onBlur = slot.blur
        )

        is FieldInput.Messenger -> MessengerInputField(
            field = field,
            input = input,
            error = slot.error,
            showCountry = slot.formError.isInvalidPhone(),
            defaultRegion = region,
            phoneSupport = phoneSupport,
            enabled = slot.enabled,
            onChange = slot.change,
            onBlur = slot.blur
        )

        is FieldInput.Scan -> ScanInputField(
            field = field,
            input = input,
            error = slot.error,
            enabled = slot.enabled,
            onRead = onReadScan?.let { read -> { read(field.id) } },
            onChange = slot.changeAndLeave
        )

        // Every other input kind is drawn by FormField.
        else -> Unit
    }
}

private fun FormError?.isInvalidPhone(): Boolean = this == FormError.Invalid(ValidationError.INVALID_PHONE) ||
    (this as? FormError.Messenger)?.error == MessengerInputError.INVALID_PHONE

/** The unit of a `NUMBER`, the percent sign of a `PERCENT` and the currency symbol of a `MONEY` field. */
@Composable
private fun suffix(field: FieldDefinition, values: RecordValues, environment: FormEnvironment): String? =
    when (field.type) {
        FieldType.NUMBER -> field.unit?.let { stringResource(it.resId) }

        FieldType.PERCENT -> DecimalFormatSymbols.getInstance(environment.locale).percent.toString()

        FieldType.MONEY -> RecordValidator.resolveCurrency(field.currency, values, environment.appCurrency)
            ?.getSymbol(environment.locale)

        else -> null
    }
