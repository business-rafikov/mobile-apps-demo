package com.businessdatamanager.core.ui.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.form.onBlur
import com.businessdatamanager.core.ui.locale.formattingLocale

/**
 * The phone input control (`claude/main/field-types.md`, *Phone input control*): one LTR field with the phone keyboard.
 * When [showCountry] is set (the input is invalid, or a country was already picked), the country button below it opens
 * the searchable country list, preselected with [defaultRegion].
 *
 * @param error the localized inline error, `null` while there is none to show (validation after the first blur)
 */
@Composable
fun PhoneInputField(
    value: PhoneInputValue,
    onValueChange: (PhoneInputValue) -> Unit,
    label: String,
    error: String?,
    showCountry: Boolean,
    defaultRegion: String,
    support: PhoneSupport,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onBlur: () -> Unit = {}
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value.text,
            onValueChange = { text -> onValueChange(value.copy(text = text.filter(PhoneInputValue::accepts))) },
            label = { Text(label) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            // A phone number is always written left to right (claude/main/localization.md §5).
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
            modifier = Modifier.fillMaxWidth().onBlur(onBlur)
        )
        if (showCountry) {
            PhoneCountryButton(
                chosenRegion = value.chosenRegion,
                defaultRegion = defaultRegion,
                support = support,
                enabled = enabled,
                onRegionChosen = { onValueChange(value.copy(chosenRegion = it)) }
            )
        }
    }
}

/** The country button of the phone input control, showing the picked or default country, and its country list. */
@Composable
fun PhoneCountryButton(
    chosenRegion: String?,
    defaultRegion: String,
    support: PhoneSupport,
    enabled: Boolean,
    onRegionChosen: (String) -> Unit
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val locale = formattingLocale()
    val resources = LocalResources.current
    val selected = chosenRegion ?: defaultRegion
    val country = support.regions.firstOrNull { it.code == selected }
    OutlinedButton(onClick = { picking = true }, enabled = enabled) {
        Text(country?.let { countryLabel(resources, it, locale) } ?: stringResource(R.string.form_phone_country_choose))
    }
    if (picking) {
        CountryPickerDialog(
            regions = support.regions,
            recentRegions = support.recentRegions,
            selected = selected,
            foldDiacritics = support.foldDiacritics,
            onSelect = { region ->
                picking = false
                onRegionChosen(region)
            },
            onDismiss = { picking = false }
        )
    }
}
