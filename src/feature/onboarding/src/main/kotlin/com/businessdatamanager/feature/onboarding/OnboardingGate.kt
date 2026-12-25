package com.businessdatamanager.feature.onboarding

import android.content.res.Resources
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.language.AppLanguages
import com.businessdatamanager.core.ui.legal.LegalTexts
import com.businessdatamanager.core.ui.legal.rememberLegalDocument
import com.businessdatamanager.core.ui.locale.systemRegion

/**
 * Shows onboarding in front of [content] until the current legal documents are accepted
 * (claude/main/privacy-legal.md, *Adults only*; claude/main/architecture.md, *Navigation*): on first launch the
 * language, the country and currency, the 18+ confirmation, the terms and the encryption notice; after a change of
 * the documents only the updated terms.
 */
@Composable
fun OnboardingGate(onCloseApp: () -> Unit, content: @Composable () -> Unit) {
    val viewModel: OnboardingViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    when (val current = state) {
        OnboardingState.Loading -> Unit
        OnboardingState.Done -> content()
        is OnboardingState.Active -> ActiveOnboarding(current, viewModel, onCloseApp)
    }
}

@Composable
private fun ActiveOnboarding(state: OnboardingState.Active, viewModel: OnboardingViewModel, onCloseApp: () -> Unit) {
    val context = LocalContext.current
    val appLocale = LocalConfiguration.current.locales[0]
    val legal = remember(context) { LegalTexts(context.assets) }
    val language = remember(legal, appLocale) { legal.language(appLocale) }
    val documents = remember(legal, language) { legal.documents(language) }
    val reading = state.reading

    if (reading != null) {
        LegalDocumentScreen(reading, rememberLegalDocument(reading), onBack = viewModel::closeDocument)
        return
    }

    state.failure?.let { SaveFailedDialog(it, onRead = viewModel::failureRead) }
    when (state.step) {
        OnboardingStep.LANGUAGE -> {
            val system = remember { systemLanguage() }
            LanguageScreen(
                languages = AppLanguages.shipped,
                initial = AppLanguages.current() ?: system,
                onContinue = { tag ->
                    viewModel.showRegion()
                    // Confirming the system language keeps following the system (claude/main/localization.md §3).
                    AppLanguages.apply(if (tag == system) null else tag)
                }
            )
        }

        OnboardingStep.REGION -> {
            val system = remember { systemRegion() }
            RegionScreen(
                initialRegion = system,
                // Confirming the system region keeps following the system, like the language.
                onContinue = { region, currency -> viewModel.regionChosen(region.takeIf { it != system }, currency) },
                busy = state.busy
            )
        }

        OnboardingStep.ADULT -> AdultScreen(onAnswer = viewModel::adultAnswered)

        OnboardingStep.NOT_ADULT -> NotAdultScreen(onBack = viewModel::showAdultQuestion, onCloseApp = onCloseApp)

        OnboardingStep.TERMS -> TermsScreen(
            isUpdate = state.isUpdate,
            documents = documents,
            opened = state.opened,
            onOpen = viewModel::open,
            onAccept = { viewModel.accept(language) },
            busy = state.busy
        )

        OnboardingStep.ENCRYPTION -> EncryptionNoticeScreen(
            onTurnOn = viewModel::turnOnEncryption,
            onNotNow = viewModel::notNow,
            busy = state.busy
        )
    }
}

@Composable
private fun SaveFailedDialog(error: Exception, onRead: () -> Unit) = AlertDialog(
    onDismissRequest = onRead,
    text = {
        val text = if (error.isStorageFull()) R.string.errors_storage_full else R.string.errors_save_failed
        Text(stringResource(text))
    },
    confirmButton = { TextButton(onClick = onRead) { Text(stringResource(R.string.common_action_ok)) } }
)

/** The system locale list, not the app language. */
private fun systemLanguage(): String {
    val locales = Resources.getSystem().configuration.locales
    return AppLanguages.systemLanguage((0 until locales.size()).map { locales[it] })
}
