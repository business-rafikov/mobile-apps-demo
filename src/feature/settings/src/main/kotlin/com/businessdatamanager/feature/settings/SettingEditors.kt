package com.businessdatamanager.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.language.LanguagePicker
import com.businessdatamanager.core.ui.locale.CurrencyPickerDialog
import com.businessdatamanager.core.ui.locale.RegionPickerDialog
import com.businessdatamanager.core.ui.locale.currencyLabel
import com.businessdatamanager.core.ui.locale.formattingLocale
import java.util.Currency

/** The dialog that changes one setting; the languages have a page of their own ([LanguageChoice]). */
@Composable
internal fun SettingEditorDialog(name: String, editor: SettingEditor, foldDiacritics: Boolean, onClose: () -> Unit) {
    when (editor) {
        is SettingEditor.Options -> OptionsDialog(name, editor, onClose)

        is SettingEditor.TextInput -> TextDialog(name, editor, onClose)

        is SettingEditor.KeepRecords -> KeepRecordsDialog(name, editor, onClose)

        is SettingEditor.Region -> RegionPickerDialog(
            title = name,
            selected = editor.selected,
            foldDiacritics = foldDiacritics,
            onSelect = {
                editor.onSelect(it)
                onClose()
            },
            onDismiss = onClose,
            special = editor.special
        )

        is SettingEditor.CurrencyChoice -> CurrencyChange(editor, foldDiacritics, onClose)

        is SettingEditor.Language -> Unit
    }
}

/** The entry without a language of its own, then the language list of onboarding. */
@Composable
internal fun LanguageChoice(editor: SettingEditor.Language, languages: List<String>, onClose: () -> Unit) {
    val select = { tag: String? ->
        onClose()
        if (tag != editor.selected) editor.onSelect(tag)
    }
    OptionRow(Option(editor.defaultLabel, editor.selected == null) { select(null) })
    LanguagePicker(
        languages = languages,
        selected = editor.selected.orEmpty(),
        onSelect = select,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun OptionsDialog(name: String, editor: SettingEditor.Options, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(name) },
    text = {
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            editor.options.forEach { option ->
                OptionRow(
                    Option(option.label, option.selected) {
                        option.onSelect()
                        onClose()
                    }
                )
            }
        }
    },
    confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_action_cancel)) } }
)

/** The fixed periods apply at once; the custom one after its number of days was entered. */
@Composable
internal fun KeepRecordsDialog(
    name: String,
    editor: SettingEditor.KeepRecords,
    onClose: () -> Unit,
    initiallyCustom: Boolean = editor.customDays != null
) {
    var isCustom by rememberSaveable { mutableStateOf(initiallyCustom) }
    var text by rememberSaveable { mutableStateOf(editor.customDays?.toString().orEmpty()) }
    val days = wholeNumber(text)?.takeIf { it in 1..MAX_KEEP_DAYS }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(name) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                editor.options.forEach { option ->
                    OptionRow(
                        Option(option.label, option.selected && !isCustom) {
                            option.onSelect()
                            onClose()
                        }
                    )
                }
                OptionRow(Option(stringResource(R.string.data_retention_custom), isCustom) { isCustom = true })
                if (isCustom) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(R.string.data_retention_custom)) },
                        singleLine = true,
                        isError = text.isNotEmpty() && days == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (isCustom) {
                TextButton(
                    onClick = {
                        days?.let(editor.onCustomDays)
                        onClose()
                    },
                    enabled = days != null
                ) { Text(stringResource(R.string.common_action_ok)) }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}

/** Digits of any script; `null` for anything else. */
internal fun wholeNumber(text: String): Int? = text.trim()
    .map { Character.digit(it, DECIMAL) }
    .takeIf { digits -> digits.isNotEmpty() && digits.size <= MAX_DIGITS && digits.all { it >= 0 } }
    ?.fold(0) { number, digit -> number * DECIMAL + digit }

private const val DECIMAL = 10
private const val MAX_DIGITS = 6

/** About 100 years. */
private const val MAX_KEEP_DAYS = 36_500

@Composable
private fun OptionRow(option: Option) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .selectable(selected = option.selected, role = Role.RadioButton, onClick = option.onSelect),
    verticalAlignment = Alignment.CenterVertically
) {
    RadioButton(selected = option.selected, onClick = null)
    Text(option.label, modifier = Modifier.padding(start = 12.dp))
}

@Composable
private fun TextDialog(name: String, editor: SettingEditor.TextInput, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(editor.text) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(name) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(name) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (editor.isEmail) KeyboardType.Email else KeyboardType.Text
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    editor.onSave(text.trim().ifEmpty { null })
                    onClose()
                }
            ) { Text(stringResource(R.string.common_action_ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}

/** The currency list; another currency is confirmed, because stored amounts are never converted. */
@Composable
private fun CurrencyChange(editor: SettingEditor.CurrencyChoice, foldDiacritics: Boolean, onClose: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val code = chosen
    if (code == null) {
        CurrencyPickerDialog(
            selected = editor.selected,
            foldDiacritics = foldDiacritics,
            onSelect = { if (it == editor.selected) onClose() else chosen = it },
            onDismiss = onClose
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(currencyLabel(LocalResources.current, Currency.getInstance(code), formattingLocale())) },
        text = { Text(stringResource(R.string.settings_currency_change)) },
        confirmButton = {
            TextButton(
                onClick = {
                    editor.onSelect(code)
                    onClose()
                }
            ) { Text(stringResource(R.string.common_action_ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}
