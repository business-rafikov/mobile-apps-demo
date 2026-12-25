package com.businessdatamanager.feature.settings.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.businessdatamanager.core.settings.ExportFormatRegion
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.share.ShareTexts
import com.businessdatamanager.core.ui.language.AppLanguages
import com.businessdatamanager.core.ui.legal.LegalDocument
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.settings.DataActions
import com.businessdatamanager.feature.settings.DataQuestions
import com.businessdatamanager.feature.settings.DataViewModel
import com.businessdatamanager.feature.settings.DomainSettingActions
import com.businessdatamanager.feature.settings.SecurityActions
import com.businessdatamanager.feature.settings.SettingGroups
import com.businessdatamanager.feature.settings.SettingsActions
import com.businessdatamanager.feature.settings.SettingsScreen
import com.businessdatamanager.feature.settings.SettingsViewModel
import com.businessdatamanager.feature.settings.about.AboutActions
import com.businessdatamanager.feature.settings.about.AboutFacts
import com.businessdatamanager.feature.settings.about.AboutViewModel
import com.businessdatamanager.feature.settings.about.ClearDiagnosticsDialog
import com.businessdatamanager.feature.settings.securityActions
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.merge
import kotlinx.serialization.Serializable

/**
 * @property security opens the page at its Security section
 * @property data opens the page at its Data section
 */
@Serializable
data class SettingsRoute(val security: Boolean = false, val data: Boolean = false)

/** Opens the pages that the entries of the Settings page lead to. */
class SettingsPages(
    val openBackup: () -> Unit,
    val openRestore: () -> Unit,
    val openHistory: () -> Unit,
    val openLegal: (LegalDocument) -> Unit,
    val openContacts: () -> Unit,
    val openLicences: () -> Unit,
    val openDiagnostics: () -> Unit
)

/**
 * @param title the displayed name of the Settings section
 * @param onRestart starts the app again; no database may be open while the stored data is encrypted or decrypted
 */
fun NavGraphBuilder.settingsScreen(
    @StringRes title: Int,
    navigation: SectionNavigation,
    pages: SettingsPages,
    onRestart: () -> Unit
) {
    composable<SettingsRoute> { entry ->
        Settings(
            viewModel = hiltViewModel(),
            dataViewModel = hiltViewModel(),
            aboutViewModel = hiltViewModel(),
            title = stringResource(title),
            navigation = navigation,
            pages = pages,
            route = entry.toRoute(),
            onRestart = onRestart
        )
    }
}

@Composable
private fun Settings(
    viewModel: SettingsViewModel,
    dataViewModel: DataViewModel,
    aboutViewModel: AboutViewModel,
    title: String,
    navigation: SectionNavigation,
    pages: SettingsPages,
    route: SettingsRoute,
    onRestart: () -> Unit
) {
    val security = securityActions(viewModel, onRestart)
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val dataSettings by dataViewModel.state.collectAsStateWithLifecycle()
    val state = settings?.copy(data = dataSettings)
    DataQuestions(
        viewModel = dataViewModel,
        needsUnlock = state?.security?.settings?.allowEncryption == true,
        openBackup = pages.openBackup,
        onRestart = onRestart
    )
    val about = aboutActions(aboutViewModel, pages)
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel, dataViewModel, resources) {
        merge(viewModel.messages, dataViewModel.messages).collect { snackbar.showSnackbar(resources.getString(it)) }
    }
    val locale = formattingLocale()
    val foldDiacritics = state?.general?.foldDiacritics ?: true
    val groups = remember(state, context, locale) {
        state?.let {
            SettingGroups(
                context = context,
                locale = locale,
                appLanguage = AppLanguages.current(),
                defaultSubject = defaultSubject(
                    ShareTexts(context, context.applicationInfo.labelRes),
                    it.export,
                    locale
                ),
                about = AboutFacts.of(context),
                actions = viewModel.actions(
                    security,
                    dataViewModel.actions(pages),
                    about
                )
            ).of(it)
        }
    }
    SettingsScreen(
        title = title,
        navigation = navigation,
        groups = groups,
        search = remember(locale, foldDiacritics) { TextSearch(locale, foldDiacritics) },
        foldDiacritics = foldDiacritics,
        startAt = { (route.security && it.isSecurity) || (route.data && it.isData) },
        snackbar = snackbar
    )
}

@Composable
private fun aboutActions(viewModel: AboutViewModel, pages: SettingsPages): AboutActions {
    var clearing by rememberSaveable { mutableStateOf(false) }
    if (clearing) {
        ClearDiagnosticsDialog(
            onConfirm = {
                clearing = false
                viewModel.clearDiagnostics()
            },
            onDismiss = { clearing = false }
        )
    }
    return AboutActions(
        openLegal = pages.openLegal,
        openContacts = pages.openContacts,
        openLicences = pages.openLicences,
        openDiagnostics = pages.openDiagnostics,
        clearDiagnostics = { clearing = true }
    )
}

private fun SettingsViewModel.actions(security: SecurityActions, data: DataActions, about: AboutActions) =
    SettingsActions(
        setLanguage = AppLanguages::apply,
        setTheme = ::setTheme,
        setIconStyle = ::setIconStyle,
        setRegion = ::setRegion,
        setCurrency = ::setCurrency,
        setFoldDiacritics = ::setFoldDiacritics,
        updateExport = ::updateExport,
        security = security,
        data = data,
        about = about,
        domain = DomainSettingActions(::setDomainSetting, ::setDomainSetting)
    )

private fun DataViewModel.actions(pages: SettingsPages) = DataActions(
    keepRecords = ::setKeepRecords,
    cleanupInterval = ::setCleanupInterval,
    deleteExpiredTasks = ::setDeleteExpiredTasks,
    backupReminder = ::setBackupReminder,
    openBackup = pages.openBackup,
    openRestore = pages.openRestore,
    openHistory = pages.openHistory,
    deleteAll = ::askDeleteAll
)

/** The subject an email sent today would get. */
private fun defaultSubject(texts: ShareTexts, export: ExportSettings, locale: Locale): String {
    val language = export.language?.let(Locale::forLanguageTag) ?: locale
    val region = when (val region = export.region) {
        ExportFormatRegion.Machine -> null
        ExportFormatRegion.SameAsApp -> locale.country
        is ExportFormatRegion.Region -> region.code
    }
    val formatting = region?.let { Locale.Builder().setLocale(language).setRegion(it).build() }
    return texts.subject(language, formatting, LocalDate.now())
}
