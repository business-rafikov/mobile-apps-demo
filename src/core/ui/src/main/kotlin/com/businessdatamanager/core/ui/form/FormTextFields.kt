package com.businessdatamanager.core.ui.form

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType

/** Calls [onBlur] when the element loses the focus it had: validation starts after the first blur. */
fun Modifier.onBlur(onBlur: () -> Unit): Modifier = this then BlurElement(onBlur)

private data class BlurElement(val onBlur: () -> Unit) : ModifierNodeElement<BlurNode>() {
    override fun create() = BlurNode(onBlur)

    override fun update(node: BlurNode) {
        node.onBlur = onBlur
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "onBlur"
    }
}

private class BlurNode(var onBlur: () -> Unit) :
    Modifier.Node(),
    FocusEventModifierNode {
    private var focused = false

    override fun onFocusEvent(focusState: FocusState) {
        if (focused && !focusState.isFocused) onBlur()
        focused = focusState.isFocused
    }
}

/** The label of a field, marked when it is required. */
@Composable
fun fieldLabel(field: FieldDefinition): String {
    val label = stringResource(field.label.resId)
    return if (field.required) stringResource(R.string.form_label_required, label) else label
}

/** Whether the field's content is always written left to right (`claude/main/field-types.md`, "LTR field"). */
fun FieldDefinition.isLtr(): Boolean = type == FieldType.EMAIL || type == FieldType.PHONE ||
    type == FieldType.PHONE_E164 || type.messenger != null || constraints.inputMask?.isCode == true

/** `TEXT`, `MULTILINE`, `EMAIL` and `PHONE` (as entered). */
@Composable
internal fun TextInputField(
    field: FieldDefinition,
    input: FieldInput.Text,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit,
    onBlur: () -> Unit
) {
    val multiline = field.type == FieldType.MULTILINE
    OutlinedTextField(
        value = input.text,
        onValueChange = { onChange(FieldInput.Text(it)) },
        label = { Text(fieldLabel(field)) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = !multiline,
        minLines = if (multiline) MULTILINE_MIN_LINES else 1,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = when (field.type) {
                FieldType.EMAIL -> KeyboardType.Email
                FieldType.PHONE -> KeyboardType.Phone
                else -> KeyboardType.Text
            },
            capitalization = if (field.isLtr()) KeyboardCapitalization.None else KeyboardCapitalization.Sentences
        ),
        textStyle = ltrIf(field.isLtr()),
        modifier = Modifier.fillMaxWidth().onBlur(onBlur)
    )
}

/** `NUMBER`, `MONEY` and `PERCENT`, with the unit, currency symbol or percent sign after the number. */
@Composable
internal fun NumberInputField(
    field: FieldDefinition,
    input: FieldInput.Number,
    suffix: String?,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit,
    onBlur: () -> Unit
) {
    OutlinedTextField(
        value = input.text,
        onValueChange = { onChange(FieldInput.Number(it)) },
        label = { Text(fieldLabel(field)) },
        suffix = suffix?.let { { Text(it) } },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().onBlur(onBlur)
    )
}

@Composable
internal fun ltrIf(ltr: Boolean) =
    if (ltr) LocalTextStyle.current.copy(textDirection = TextDirection.Ltr) else LocalTextStyle.current

private const val MULTILINE_MIN_LINES = 3
