package com.businessdatamanager.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.ui.locale.CurrencyPickerDialog
import com.businessdatamanager.core.ui.locale.currencyLabel
import com.businessdatamanager.core.ui.locale.formattingLocale
import java.util.Currency

/** `CHOICE`: a dropdown of the declared options, or the searchable currency list for ISO 4217 options. */
@Composable
internal fun ChoiceInputField(
    field: FieldDefinition,
    input: FieldInput.Choice,
    error: String?,
    enabled: Boolean,
    foldDiacritics: Boolean,
    onChange: (FieldInput) -> Unit
) {
    when (val options = field.options) {
        is ChoiceOptions.Declared -> DeclaredChoice(field, options, input, error, enabled, onChange)

        ChoiceOptions.Currencies -> CurrencyChoice(field, input, error, enabled, foldDiacritics, onChange)

        // DomainConfigChecker requires options for every choice field.
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeclaredChoice(
    field: FieldDefinition,
    options: ChoiceOptions.Declared,
    input: FieldInput.Choice,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.options.firstOrNull { it.key == input.key }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = selected?.let { stringResource(it.label.resId) }.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(fieldLabel(field)) },
            placeholder = { Text(stringResource(R.string.form_value_not_set)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (!field.required) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.form_value_not_set)) },
                    onClick = {
                        expanded = false
                        onChange(FieldInput.Choice())
                    }
                )
            }
            options.options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label.resId)) },
                    onClick = {
                        expanded = false
                        onChange(FieldInput.Choice(option.key))
                    }
                )
            }
        }
    }
}

@Composable
private fun CurrencyChoice(
    field: FieldDefinition,
    input: FieldInput.Choice,
    error: String?,
    enabled: Boolean,
    foldDiacritics: Boolean,
    onChange: (FieldInput) -> Unit
) {
    val locale = formattingLocale()
    val resources = LocalResources.current
    var picking by rememberSaveable { mutableStateOf(false) }
    val selected = input.key?.let { key -> runCatching { Currency.getInstance(key) }.getOrNull() }
    PickerField(
        label = fieldLabel(field),
        shown = selected?.let { currencyLabel(resources, it, locale) }.orEmpty(),
        error = error,
        enabled = enabled,
        hasValue = selected != null,
        onOpen = { picking = true },
        onClear = { onChange(FieldInput.Choice()) }
    )
    if (picking) {
        CurrencyPickerDialog(
            selected = input.key,
            foldDiacritics = foldDiacritics,
            onSelect = { code ->
                picking = false
                onChange(FieldInput.Choice(code))
            },
            onDismiss = { picking = false }
        )
    }
}

/** `MULTI_CHOICE`: one chip per declared option. */
@Composable
internal fun MultiChoiceInputField(
    field: FieldDefinition,
    input: FieldInput.MultiChoice,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit
) {
    val options = (field.options as? ChoiceOptions.Declared)?.options.orEmpty()
    LabeledGroup(fieldLabel(field), error) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val selected = option.key in input.keys
                FilterChip(
                    selected = selected,
                    onClick = {
                        val keys = if (selected) input.keys - option.key else input.keys + option.key
                        onChange(FieldInput.MultiChoice(keys))
                    },
                    label = { Text(stringResource(option.label.resId)) },
                    enabled = enabled
                )
            }
        }
    }
}

/** `BOOLEAN`: the three-state control Yes / No / Not set. */
@Composable
internal fun BooleanInputField(
    field: FieldDefinition,
    input: FieldInput.Bool,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit
) {
    val choices = listOf(
        true to R.string.form_boolean_yes,
        false to R.string.form_boolean_no,
        null to R.string.form_value_not_set
    )
    LabeledGroup(fieldLabel(field), error) {
        SingleChoiceButtons(choices.map { (value, text) -> value to stringResource(text) }, input.value, enabled) {
            onChange(FieldInput.Bool(it))
        }
    }
}

/** A field label above a group of controls, with the inline error below them. */
@Composable
fun LabeledGroup(label: String, error: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        content()
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { error(error) }
            )
        }
    }
}
