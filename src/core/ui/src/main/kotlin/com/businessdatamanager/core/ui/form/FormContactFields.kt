package com.businessdatamanager.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerService
import com.businessdatamanager.core.ui.phone.PhoneCountryButton
import com.businessdatamanager.core.ui.phone.PhoneSupport

/**
 * `MSG_*` (`claude/main/field-types.md`, *Messenger contacts*): one LTR field, the Phone number / Username selector for
 * services that find people by phone, the workspace for Slack and the messenger name for other messengers. A phone
 * number gets the country button of the phone input control once it is invalid or a country was picked.
 */
@Composable
internal fun MessengerInputField(
    field: FieldDefinition,
    input: FieldInput.Messenger,
    error: String?,
    showCountry: Boolean,
    defaultRegion: String,
    phoneSupport: PhoneSupport,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit,
    onBlur: () -> Unit
) {
    val service = requireNotNull(field.type.messenger)
    val kind = FormReader.messengerKind(service, input)
    val extraFields = service == MessengerService.SLACK || service == MessengerService.GENERAL
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (extraFields) Text(fieldLabel(field), style = MaterialTheme.typography.bodyLarge)
        if (service == MessengerService.GENERAL) {
            PlainField(stringResource(R.string.form_messenger_name_label), input.messengerName, enabled, onBlur) {
                onChange(input.copy(messengerName = it))
            }
        }
        if (service == MessengerService.SLACK) {
            PlainField(
                stringResource(R.string.form_messenger_workspace_label),
                input.workspace,
                enabled,
                onBlur,
                ltr = true
            ) {
                onChange(input.copy(workspace = it))
            }
        }
        if (service.acceptsPhone) {
            KindSelector(service, kind, enabled) { onChange(input.copy(kind = it.name)) }
        }
        OutlinedTextField(
            value = input.text,
            onValueChange = { onChange(input.copy(text = it)) },
            label = { Text(identifierLabel(field, service, kind)) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (kind == ContactKind.PHONE) KeyboardType.Phone else KeyboardType.Uri,
                capitalization = KeyboardCapitalization.None
            ),
            textStyle = ltrIf(true),
            modifier = Modifier.fillMaxWidth().onBlur(onBlur)
        )
        if (kind == ContactKind.PHONE && (showCountry || input.chosenRegion != null)) {
            PhoneCountryButton(
                chosenRegion = input.chosenRegion,
                defaultRegion = defaultRegion,
                support = phoneSupport,
                enabled = enabled,
                onRegionChosen = { onChange(input.copy(chosenRegion = it)) }
            )
        }
    }
}

@Composable
private fun identifierLabel(field: FieldDefinition, service: MessengerService, kind: ContactKind): String = when {
    service == MessengerService.SLACK -> stringResource(R.string.form_messenger_member_id_label)

    service == MessengerService.GENERAL -> stringResource(
        if (kind == ContactKind.PHONE) R.string.form_messenger_kind_phone else R.string.form_messenger_kind_username
    )

    else -> fieldLabel(field)
}

@Composable
private fun KindSelector(
    service: MessengerService,
    kind: ContactKind,
    enabled: Boolean,
    onKind: (ContactKind) -> Unit
) {
    // Services that call their identifier an ID (claude/main/field-types.md, *Messenger contacts*).
    val usernameText = if (service in
        ID_SERVICES
    ) {
        R.string.form_messenger_kind_id
    } else {
        R.string.form_messenger_kind_username
    }
    val choices = listOf(ContactKind.PHONE to R.string.form_messenger_kind_phone, ContactKind.USERNAME to usernameText)
    SingleChoiceButtons(choices.map { (value, text) -> value to stringResource(text) }, kind, enabled, onKind)
}

@Composable
private fun PlainField(
    label: String,
    value: String,
    enabled: Boolean,
    onBlur: () -> Unit,
    ltr: Boolean = false,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        textStyle = ltrIf(ltr),
        modifier = Modifier.fillMaxWidth().onBlur(onBlur)
    )
}

/**
 * `QR` and `BARCODE` (`claude/features/scanned-codes.md`): read only. The code is read from a picture ([onRead]),
 * cleared, or read again; never typed. The text is shown as plain LTR text, with the format for barcodes.
 */
@Composable
internal fun ScanInputField(
    field: FieldDefinition,
    input: FieldInput.Scan,
    error: String?,
    enabled: Boolean,
    onRead: (() -> Unit)?,
    onChange: (FieldInput) -> Unit
) {
    val scan = input.json?.let(ScanJson::decode)
    LabeledGroup(fieldLabel(field), error) {
        if (scan == null) {
            Text(stringResource(R.string.form_scan_none), style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(
                text = scan.text,
                style = ltrIf(true).merge(MaterialTheme.typography.bodyMedium),
                maxLines = SCAN_MAX_LINES,
                overflow = TextOverflow.Ellipsis
            )
            if (field.type == FieldType.BARCODE) {
                Text(
                    text = stringResource(R.string.form_scan_format, scan.format.name),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onRead != null) {
                OutlinedButton(onClick = onRead, enabled = enabled) {
                    Text(stringResource(if (scan == null) R.string.form_scan_read else R.string.form_scan_read_again))
                }
            }
            if (input.json != null) {
                TextButton(onClick = { onChange(FieldInput.Scan()) }, enabled = enabled) {
                    Text(stringResource(R.string.form_action_clear))
                }
            }
        }
    }
}

private val ID_SERVICES = setOf(MessengerService.WECHAT, MessengerService.LINE, MessengerService.KAKAOTALK)
private const val SCAN_MAX_LINES = 4
