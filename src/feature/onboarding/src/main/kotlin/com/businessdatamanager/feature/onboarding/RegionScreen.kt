package com.businessdatamanager.feature.onboarding

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.SystemCurrency
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.locale.CurrencyPickerDialog
import com.businessdatamanager.core.ui.locale.RegionPickerDialog
import com.businessdatamanager.core.ui.locale.currencyLabel
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.locale.regionLabel
import java.util.Currency
import java.util.Locale

/**
 * The country, which sets the formats, and the app currency (`claude/main/localization.md` §3). The currency follows
 * the country until the user chooses one; Continue needs both.
 */
@Composable
internal fun RegionScreen(
    initialRegion: String?,
    onContinue: (region: String, currency: Currency) -> Unit,
    busy: Boolean = false
) {
    var region by rememberSaveable { mutableStateOf(initialRegion) }
    var chosenCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    val currency = chosenCurrency?.let(Currency::getInstance) ?: region?.let(::currencyOf)
    val locale = formattingLocale()
    val resources = LocalResources.current

    OnboardingPage(
        title = R.string.onboarding_region_title,
        actions = {
            BusyButton(
                text = stringResource(R.string.onboarding_continue),
                busy = busy,
                onClick = { region?.let { code -> currency?.let { onContinue(code, it) } } },
                enabled = region != null && currency != null
            )
        }
    ) {
        Text(stringResource(R.string.onboarding_region_body))
        LabeledGroup(stringResource(R.string.onboarding_region_country_label), error = null) {
            Text(region?.let { regionLabel(it, locale) } ?: stringResource(R.string.form_value_not_set))
            OutlinedButton(onClick = { picking = Picking.REGION }, enabled = !busy) {
                Text(stringResource(R.string.form_phone_country_choose))
            }
        }
        LabeledGroup(stringResource(R.string.form_currency_title), error = null) {
            Text(currency?.let { currencyLabel(resources, it, locale) } ?: stringResource(R.string.form_value_not_set))
            OutlinedButton(onClick = { picking = Picking.CURRENCY }, enabled = !busy) {
                Text(stringResource(R.string.onboarding_region_currency_choose))
            }
        }
    }

    when (picking) {
        Picking.REGION -> RegionPickerDialog(
            title = stringResource(R.string.onboarding_region_country_label),
            selected = region,
            foldDiacritics = true,
            onSelect = {
                region = it
                picking = null
            },
            onDismiss = { picking = null }
        )

        Picking.CURRENCY -> CurrencyPickerDialog(
            selected = currency?.currencyCode,
            foldDiacritics = true,
            onSelect = {
                chosenCurrency = it
                picking = null
            },
            onDismiss = { picking = null }
        )

        null -> Unit
    }
}

private enum class Picking { REGION, CURRENCY }

private fun currencyOf(region: String): Currency? =
    SystemCurrency.firstOf(listOf(Locale.Builder().setRegion(region).build()))
