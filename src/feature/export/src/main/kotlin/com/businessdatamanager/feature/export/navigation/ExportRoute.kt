package com.businessdatamanager.feature.export.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.export.AppLocales
import com.businessdatamanager.feature.export.ExportActions
import com.businessdatamanager.feature.export.ExportScreen
import com.businessdatamanager.feature.export.ExportViewModel
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareEvents
import com.businessdatamanager.feature.export.ShareViewModel
import com.businessdatamanager.feature.export.rememberSave
import kotlinx.serialization.Serializable

/** The export of what a section handed to `ExportController.prepare`. */
@Serializable
data object ExportRoute

/**
 * @param securityName the displayed name of the page that turns file protection on
 * @param onOpenSecurity opens that page
 */
fun NavGraphBuilder.exportScreen(
    @StringRes securityName: Int,
    navigation: SectionNavigation,
    onOpenSecurity: () -> Unit
) {
    composable<ExportRoute> {
        val viewModel: ExportViewModel = hiltViewModel()
        val state by viewModel.state.collectAsState()
        val locales = AppLocales(LocalConfiguration.current.locales[0], formattingLocale())
        // After the process was restarted there is nothing left to export.
        LaunchedEffect(state.request) { if (state.request == null) navigation.onBack() }
        val sharing: ShareViewModel = hiltViewModel()
        val share by sharing.state.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        ShareEvents(sharing, snackbar)
        val context = LocalContext.current
        val file = (state.run as? ExportState.Ready)?.file
        ExportScreen(
            navigation = navigation,
            state = state,
            securityName = stringResource(securityName),
            actions = ExportActions(
                onChange = viewModel::onChange,
                generatePassword = viewModel::generatePassword,
                create = { viewModel.create(locales) },
                confirmNotice = { viewModel.confirmNotice(locales, it) },
                dismissNotice = viewModel::dismissNotice,
                cancel = viewModel::cancel,
                openSecurity = onOpenSecurity
            ),
            share = share,
            shareActions = ShareActions(
                share = { sharing.share(context, it) },
                save = rememberSave(file?.file, file?.mimeType ?: ANY_TYPE, sharing)
            ),
            snackbar = snackbar
        )
    }
}

private const val ANY_TYPE = "application/octet-stream"
