package com.businessdatamanager.feature.export.navigation

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.export.ExportRunner
import com.businessdatamanager.core.export.backup.BackupState
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareEvents
import com.businessdatamanager.feature.export.backup.BackupActions
import com.businessdatamanager.feature.export.backup.BackupScreen
import com.businessdatamanager.feature.export.backup.BackupShareViewModel
import com.businessdatamanager.feature.export.backup.BackupViewModel
import com.businessdatamanager.feature.export.backup.RestoreActions
import com.businessdatamanager.feature.export.backup.RestoreScreen
import com.businessdatamanager.feature.export.backup.RestoreViewModel
import com.businessdatamanager.feature.export.rememberSave
import kotlinx.serialization.Serializable

/** Settings → Data → Create backup. */
@Serializable
data object BackupRoute

/** Settings → Data → Restore from backup. */
@Serializable
data object RestoreRoute

/** @param onOpenSecurity opens the page that turns the protection of backups on */
fun NavGraphBuilder.backupScreens(navigation: SectionNavigation, onOpenSecurity: () -> Unit) {
    composable<BackupRoute> { Backup(hiltViewModel(), hiltViewModel(), navigation, onOpenSecurity) }
    composable<RestoreRoute> { Restore(hiltViewModel(), navigation) }
}

@Composable
private fun Backup(
    viewModel: BackupViewModel,
    sharing: BackupShareViewModel,
    navigation: SectionNavigation,
    onOpenSecurity: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val share by sharing.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    ShareEvents(sharing, snackbar)
    val context = LocalContext.current
    val file = (state.run as? BackupState.Ready)?.backup?.file
    BackupScreen(
        navigation = navigation,
        state = state,
        actions = BackupActions(
            setPassword = viewModel::setPassword,
            generatePassword = viewModel::generatePassword,
            create = viewModel::create,
            cancel = viewModel::cancel,
            openSecurity = onOpenSecurity
        ),
        share = share,
        shareActions = ShareActions(
            share = { sharing.share(context, it) },
            save = rememberSave(file, ExportRunner.ZIP_MIME_TYPE, sharing)
        ),
        snackbar = snackbar
    )
}

@Composable
private fun Restore(viewModel: RestoreViewModel, navigation: SectionNavigation) {
    val state by viewModel.state.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::open)
    }
    RestoreScreen(
        navigation = navigation,
        state = state,
        actions = RestoreActions(
            // Any type: some storage apps do not know ZIP files; the content is checked.
            choose = {
                try {
                    pick.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    viewModel.cannotChoose()
                }
            },
            setPassword = viewModel::setPassword,
            unlock = viewModel::unlock,
            restore = viewModel::restore,
            cancel = viewModel::cancel
        )
    )
}
