package com.businessdatamanager.core.ui.form

import android.text.format.DateFormat
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.ui.locale.formattingLocale
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A read-only field that opens a picker when tapped, with a Clear action while it has a value. Used by date, date-time
 * and long-list choice fields.
 */
@Composable
internal fun PickerField(
    label: String,
    shown: String,
    error: String?,
    enabled: Boolean,
    hasValue: Boolean,
    onOpen: () -> Unit,
    onClear: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(interaction, enabled) {
        interaction.interactions.collect { if (it is PressInteraction.Release && enabled) onOpen() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text(stringResource(R.string.form_value_not_set)) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            enabled = enabled,
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth()
        )
        if (hasValue) {
            TextButton(onClick = onClear, enabled = enabled) { Text(stringResource(R.string.form_action_clear)) }
        }
    }
}

/** `DATE`: the date picker (first day of the week from the locale), limited to the field's min and max dates. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateInputField(
    field: FieldDefinition,
    input: FieldInput.Date,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit
) {
    val locale = formattingLocale()
    val date = input.isoDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    var picking by rememberSaveable { mutableStateOf(false) }
    PickerField(
        label = fieldLabel(field),
        shown = date?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(it) }
            .orEmpty(),
        error = error,
        enabled = enabled,
        hasValue = date != null,
        onOpen = { picking = true },
        onClear = { onChange(FieldInput.Date()) }
    )
    if (picking) {
        DateDialog(field, date, onDismiss = { picking = false }) { chosen ->
            picking = false
            onChange(FieldInput.Date(chosen.toString()))
        }
    }
}

/** `DATETIME`: a date, then a time (12 or 24 hours as the device is set), in the device time zone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateTimeInputField(
    field: FieldDefinition,
    input: FieldInput.DateTime,
    error: String?,
    enabled: Boolean,
    onChange: (FieldInput) -> Unit
) {
    val locale = formattingLocale()
    val zone = ZoneId.systemDefault()
    val current = input.epochMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var chosenDate by rememberSaveable { mutableStateOf<String?>(null) }
    PickerField(
        label = fieldLabel(field),
        shown = current?.let {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).format(it)
        }.orEmpty(),
        error = error,
        enabled = enabled,
        hasValue = current != null,
        onOpen = { pickingDate = true },
        onClear = { onChange(FieldInput.DateTime()) }
    )
    if (pickingDate) {
        DateDialog(field, current?.toLocalDate(), onDismiss = { pickingDate = false }) { date ->
            pickingDate = false
            chosenDate = date.toString()
        }
    }
    chosenDate?.let { iso ->
        TimeDialog(current?.toLocalTime(), onDismiss = { chosenDate = null }) { time ->
            chosenDate = null
            val instant = LocalDateTime.of(LocalDate.parse(iso), time).atZone(zone).toInstant()
            onChange(FieldInput.DateTime(instant.toEpochMilli()))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(
    field: FieldDefinition,
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val min = field.constraints.minDate
    val max = field.constraints.maxDate
    // The picker works with UTC midnight milliseconds.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val day = Instant.ofEpochMilli(utcTimeMillis).atOffset(ZoneOffset.UTC).toLocalDate()
                return (min == null || day >= min) && (max == null || day <= max)
            }

            override fun isSelectableYear(year: Int): Boolean =
                (min == null || year >= min.year) && (max == null || year <= max.year)
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let {
                        onConfirm(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate())
                    }
                },
                enabled = state.selectedDateMillis != null
            ) { Text(stringResource(R.string.common_action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        }
    ) { DatePicker(state = state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime?, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initial?.hour ?: 0,
        initialMinute = initial?.minute ?: 0,
        is24Hour = DateFormat.is24HourFormat(context)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.form_time_title)) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.common_action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        }
    )
}
