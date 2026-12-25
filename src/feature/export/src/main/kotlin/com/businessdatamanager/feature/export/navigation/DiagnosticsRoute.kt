package com.businessdatamanager.feature.export.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareEvents
import com.businessdatamanager.feature.export.diagnostics.DiagnosticsScreen
import com.businessdatamanager.feature.export.diagnostics.DiagnosticsUiState
import com.businessdatamanager.feature.export.diagnostics.DiagnosticsViewModel
import com.businessdatamanager.feature.export.rememberSave
import kotlinx.serialization.Serializable

/** Settings → About → Send diagnostics. */
@Serializable
data object DiagnosticsRoute

/** Here and not in Settings, because the report uses the same share targets as an export. */
fun NavGraphBuilder.diagnosticsScreen(navigation: SectionNavigation) {
    composable<DiagnosticsRoute> { Diagnostics(hiltViewModel(), navigation) }
}

@Composable
private fun Diagnostics(viewModel: DiagnosticsViewModel, navigation: SectionNavigation) {
    val report by viewModel.report.collectAsState()
    val share by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    ShareEvents(viewModel, snackbar)
    val context = LocalContext.current
    DiagnosticsScreen(
        navigation = navigation,
        state = report,
        share = share,
        actions = ShareActions(
            share = { viewModel.share(context, it) },
            save = rememberSave(
                (report as? DiagnosticsUiState.Ready)?.file,
                DiagnosticsViewModel.MIME_TYPE,
                viewModel
            )
        ),
        snackbar = snackbar
    )
}
