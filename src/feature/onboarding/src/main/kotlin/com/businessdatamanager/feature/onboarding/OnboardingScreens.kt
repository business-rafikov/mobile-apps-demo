package com.businessdatamanager.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.R as UiR
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.language.LanguagePicker
import com.businessdatamanager.core.ui.legal.LegalBlock
import com.businessdatamanager.core.ui.legal.LegalDocument
import com.businessdatamanager.core.ui.legal.LegalDocumentText
import com.businessdatamanager.core.ui.legal.title
import com.businessdatamanager.core.ui.security.AllowEncryptionDialog
import com.businessdatamanager.core.ui.security.EncryptionLawWarning

/** Every language the app ships, in the grouped language list; the system language is preselected. */
@Composable
internal fun LanguageScreen(languages: List<String>, initial: String, onContinue: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    OnboardingPage(
        title = R.string.onboarding_language_title,
        actions = { Button(onClick = { onContinue(selected) }) { Text(stringResource(R.string.onboarding_continue)) } }
    ) {
        LanguagePicker(languages = languages, selected = selected, onSelect = { selected = it })
    }
}

/** The 18+ confirmation: a yes/no attestation, never a date of birth (claude/main/privacy-legal.md, *Adults only*). */
@Composable
internal fun AdultScreen(onAnswer: (Boolean) -> Unit) {
    OnboardingPage(
        title = R.string.onboarding_adult_title,
        actions = {
            Button(onClick = { onAnswer(true) }) { Text(stringResource(R.string.onboarding_adult_yes)) }
            OutlinedButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.onboarding_adult_no)) }
        }
    ) {
        Text(stringResource(R.string.onboarding_adult_body))
    }
}

@Composable
internal fun NotAdultScreen(onBack: () -> Unit, onCloseApp: () -> Unit) {
    BackHandler(onBack = onBack)
    OnboardingPage(
        title = R.string.onboarding_not_adult_title,
        actions = {
            Button(onClick = onCloseApp) { Text(stringResource(R.string.onboarding_close_app)) }
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
        }
    ) {
        Text(stringResource(R.string.onboarding_not_adult_body))
    }
}

/** Accept is enabled only after every document was opened (claude/main/legal-texts.md, *Rendering in the app*). */
@Composable
internal fun TermsScreen(
    isUpdate: Boolean,
    documents: List<LegalDocument>,
    opened: Set<LegalDocument>,
    onOpen: (LegalDocument) -> Unit,
    onAccept: () -> Unit,
    busy: Boolean = false
) {
    val allOpened = opened.containsAll(documents)
    OnboardingPage(
        title = if (isUpdate) R.string.onboarding_terms_updated_title else R.string.onboarding_terms_title,
        actions = {
            BusyButton(
                text = stringResource(R.string.onboarding_terms_accept),
                busy = busy,
                onClick = onAccept,
                enabled = allOpened
            )
        }
    ) {
        Text(
            stringResource(if (isUpdate) R.string.onboarding_terms_updated_body else R.string.onboarding_terms_body)
        )
        Column {
            documents.forEach { document ->
                ListItem(
                    headlineContent = { Text(stringResource(document.title)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                if (document in
                                    opened
                                ) {
                                    R.string.onboarding_terms_opened
                                } else {
                                    R.string.onboarding_terms_not_opened
                                }
                            )
                        )
                    },
                    modifier = Modifier.selectable(selected = false, role = Role.Button, onClick = { onOpen(document) })
                )
            }
        }
        if (!allOpened) {
            Text(stringResource(R.string.onboarding_terms_open_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LegalDocumentScreen(document: LegalDocument, blocks: List<LegalBlock>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(document.title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(UiR.drawable.ic_action_back), stringResource(R.string.common_back))
                    }
                }
            )
        }
    ) { padding ->
        LegalDocumentText(blocks, modifier = Modifier.padding(padding))
    }
}

/**
 * The storage-encryption notice after the terms (claude/features/storage-encryption.md, *Storage encryption*): not
 * blocking; the warning about encryption laws is shown above the button that turns encryption on.
 */
@Composable
internal fun EncryptionNoticeScreen(onTurnOn: () -> Unit, onNotNow: () -> Unit, busy: Boolean = false) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    OnboardingPage(
        title = R.string.onboarding_encryption_title,
        actions = {
            BusyButton(
                text = stringResource(R.string.onboarding_encryption_turn_on),
                busy = busy,
                onClick = { confirming = true }
            )
            OutlinedButton(onClick = onNotNow, enabled = !busy) {
                Text(stringResource(R.string.onboarding_encryption_not_now))
            }
        }
    ) {
        Text(stringResource(R.string.onboarding_encryption_body))
        EncryptionLawWarning()
    }
    if (confirming) {
        AllowEncryptionDialog(
            onConfirm = {
                confirming = false
                onTurnOn()
            },
            onDismiss = { confirming = false }
        )
    }
}

/** A scrollable onboarding page with its actions below the content. */
@Composable
internal fun OnboardingPage(
    @StringRes title: Int,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            content()
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
                content = actions
            )
        }
    }
}
