package com.businessdatamanager.feature.export.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import com.businessdatamanager.feature.export.Failure
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareSection
import com.businessdatamanager.feature.export.ShareUiState

/** Settings → About → Send diagnostics: exactly what will be sent, then its targets (`claude/main/robustness.md`). */
@Composable
internal fun DiagnosticsScreen(
    navigation: SectionNavigation,
    state: DiagnosticsUiState,
    share: ShareUiState,
    actions: ShareActions,
    snackbar: SnackbarHostState? = null
) = SectionScaffold(stringResource(R.string.about_diagnostics_send), navigation, snackbar = snackbar) { padding ->
    when (state) {
        DiagnosticsUiState.Loading -> LoadingState(Modifier.padding(padding))

        DiagnosticsUiState.Empty ->
            Text(stringResource(R.string.about_diagnostics_empty), Modifier.padding(padding).padding(16.dp))

        DiagnosticsUiState.Failed -> Column(Modifier.padding(padding).padding(16.dp)) { Failure(missing = null) }

        is DiagnosticsUiState.Ready -> {
            val lines = remember(state.text) { state.text.trimEnd('\n').lines() }
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                item {
                    Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
                        ShareSection(state.file.length(), share, actions)
                        Text(stringResource(R.string.about_diagnostics_preview))
                    }
                }
                itemsIndexed(lines) { _, line -> ReportLine(line) }
            }
        }
    }
}

/** Technical English, so always left-to-right. */
@Composable
private fun ReportLine(line: String) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Text(
        line,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.fillMaxWidth()
    )
}
