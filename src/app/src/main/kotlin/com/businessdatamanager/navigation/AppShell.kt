package com.businessdatamanager.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.businessdatamanager.R
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.returnContact
import com.businessdatamanager.core.l10n.R as L10n
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.ui.section.DomainSectionScreen
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.newItemName
import com.businessdatamanager.core.ui.section.sectionName
import com.businessdatamanager.feature.capture.navigation.CaptureRoute
import com.businessdatamanager.feature.capture.navigation.captureScreen
import com.businessdatamanager.feature.categories.navigation.CategoriesRoute
import com.businessdatamanager.feature.categories.navigation.CategoryFormRoute
import com.businessdatamanager.feature.categories.navigation.categoriesScreens
import com.businessdatamanager.feature.contacts.navigation.ContactFormRoute
import com.businessdatamanager.feature.contacts.navigation.ContactsNavigation
import com.businessdatamanager.feature.contacts.navigation.ContactsRoute
import com.businessdatamanager.feature.contacts.navigation.GroupFormRoute
import com.businessdatamanager.feature.contacts.navigation.GroupsRoute
import com.businessdatamanager.feature.contacts.navigation.contactsScreens
import com.businessdatamanager.feature.export.backup.BackupReminderBanner
import com.businessdatamanager.feature.export.navigation.BackupRoute
import com.businessdatamanager.feature.export.navigation.DiagnosticsRoute
import com.businessdatamanager.feature.export.navigation.ExportRoute
import com.businessdatamanager.feature.export.navigation.RestoreRoute
import com.businessdatamanager.feature.export.navigation.backupScreens
import com.businessdatamanager.feature.export.navigation.diagnosticsScreen
import com.businessdatamanager.feature.export.navigation.exportScreen
import com.businessdatamanager.feature.home.navigation.DomainSectionRoute
import com.businessdatamanager.feature.home.navigation.HomeRoute
import com.businessdatamanager.feature.home.navigation.domainSections
import com.businessdatamanager.feature.home.navigation.homeScreen
import com.businessdatamanager.feature.home.navigation.sectionScreens
import com.businessdatamanager.feature.locations.navigation.LocationFormRoute
import com.businessdatamanager.feature.locations.navigation.LocationTitles
import com.businessdatamanager.feature.locations.navigation.LocationsRoute
import com.businessdatamanager.feature.locations.navigation.locationsScreens
import com.businessdatamanager.feature.records.navigation.RecordsRoute
import com.businessdatamanager.feature.records.navigation.recordsScreen
import com.businessdatamanager.feature.settings.navigation.DeveloperContactsRoute
import com.businessdatamanager.feature.settings.navigation.HistoryRoute
import com.businessdatamanager.feature.settings.navigation.LegalDocumentRoute
import com.businessdatamanager.feature.settings.navigation.LicenceRoute
import com.businessdatamanager.feature.settings.navigation.LicencesRoute
import com.businessdatamanager.feature.settings.navigation.SettingsPages
import com.businessdatamanager.feature.settings.navigation.SettingsRoute
import com.businessdatamanager.feature.settings.navigation.aboutScreens
import com.businessdatamanager.feature.settings.navigation.historyScreen
import com.businessdatamanager.feature.settings.navigation.settingsScreen
import com.businessdatamanager.feature.settings.storage.StorageAlertBanner
import com.businessdatamanager.feature.tasks.navigation.TaskFormRoute
import com.businessdatamanager.feature.tasks.navigation.TaskTitles
import com.businessdatamanager.feature.tasks.navigation.TasksRoute
import com.businessdatamanager.feature.tasks.navigation.tasksScreens

/**
 * Single-activity navigation shell (`claude/main/ui.md`, *Navigation*): the main page is the only hub, without a bottom
 * bar; every screen below it has Back and Home. Section names follow the domain's renames.
 *
 * @param domainScreens the screens of the domain's own sections
 * @param onItemSaved the item form was saved and has closed; tells whether the user is (still) in the Items list
 * @param openRestore opens the restore page once, above the main page
 */
@Composable
fun AppShell(
    domain: DomainConfig,
    domainScreens: Set<DomainSectionScreen>,
    onRestart: () -> Unit,
    openRestore: Boolean,
    onRestoreOpened: () -> Unit,
    onItemSaved: (isInItemsList: () -> Boolean) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val navigation = remember(navController) { navController.sectionNavigation() }
    val createContact = CreateContact(navController::createContact)
    val sectionName = { section: CommonSection -> domain.sectionName(section) }
    val domainSectionScreens = remember(domain, domainScreens) { domain.sectionScreens(domainScreens) }
    NavHost(navController = navController, startDestination = HomeRoute, modifier = modifier.fillMaxSize()) {
        homeScreen(
            title = R.string.branding_app_name,
            newItemName = domain.newItemName(),
            sectionName = sectionName,
            onNewItem = { navController.navigate(CaptureRoute()) },
            onOpen = { section -> navController.navigate(section.route()) },
            domainSections = domain.sections,
            onOpenDomainSection = { section -> navController.navigate(DomainSectionRoute(section.id)) },
            notice = {
                StorageAlertBanner(onOpenDataSettings = { navController.navigate(SettingsRoute(data = true)) })
                BackupReminderBanner(onCreateBackup = { navController.navigate(BackupRoute) })
            }
        )
        itemScreens(navController, domain, navigation, createContact, onItemSaved)
        tasksScreens(
            titles = taskTitles(sectionName),
            navigation = navigation,
            onOpen = { id -> navController.navigate(TaskFormRoute(recordId = id)) },
            onExport = navController::openExport,
            createContact = createContact
        )
        locationsScreens(
            titles = locationTitles(sectionName),
            navigation = navigation,
            onOpen = { id -> navController.navigate(LocationFormRoute(recordId = id)) },
            onExport = navController::openExport,
            createContact = createContact
        )
        contactsScreens(
            contactsTitle = sectionName(CommonSection.CONTACTS),
            groupsTitle = sectionName(CommonSection.GROUPS),
            navigation = navController.contactsNavigation(navigation)
        )
        categoriesScreens(
            title = sectionName(CommonSection.CATEGORIES),
            navigation = navigation,
            onOpen = { id -> navController.navigate(CategoryFormRoute(categoryId = id)) },
            onExport = navController::openExport
        )
        domainSections(domainSectionScreens, navigation)
        dataScreens(navController, navigation, sectionName(CommonSection.SETTINGS), onRestart)
    }
    // After the NavHost, which sets the graph.
    if (openRestore) OpenRestorePage(navController, onRestoreOpened)
}

@Composable
private fun OpenRestorePage(navController: NavHostController, onOpened: () -> Unit) = LaunchedEffect(navController) {
    navController.navigate(RestoreRoute) { launchSingleTop = true }
    onOpened()
}

/** The Items list and the item form, which leads back to it. */
private fun NavGraphBuilder.itemScreens(
    navController: NavHostController,
    domain: DomainConfig,
    navigation: SectionNavigation,
    createContact: CreateContact,
    onItemSaved: (isInItemsList: () -> Boolean) -> Unit
) {
    recordsScreen(
        title = domain.sectionName(CommonSection.ITEMS),
        navigation = navigation,
        onAddNew = { navController.navigate(CaptureRoute(closeAfterSave = true)) },
        onOpen = { id -> navController.navigate(CaptureRoute(recordId = id)) },
        onExport = navController::openExport
    )
    captureScreen(
        newTitle = domain.newItemName(),
        itemsTitle = domain.sectionName(CommonSection.ITEMS),
        categoriesTitle = domain.sectionName(CommonSection.CATEGORIES),
        contactsTitle = domain.sectionName(CommonSection.CONTACTS),
        navigation = navigation,
        onSavedAndClosed = {
            navigation.onBack()
            onItemSaved { navController.currentDestination?.hasRoute<RecordsRoute>() == true }
        },
        createContact = createContact
    )
}

/** Export, backup, restore and Settings, which lead to one another. */
private fun NavGraphBuilder.dataScreens(
    navController: NavHostController,
    navigation: SectionNavigation,
    settingsTitle: Int,
    onRestart: () -> Unit
) {
    val openSecurity = { navController.navigate(SettingsRoute(security = true)) }
    exportScreen(securityName = L10n.string.security_title, navigation = navigation, onOpenSecurity = openSecurity)
    backupScreens(navigation, onOpenSecurity = openSecurity)
    settingsScreen(
        title = settingsTitle,
        navigation = navigation,
        pages = SettingsPages(
            openBackup = { navController.navigate(BackupRoute) },
            openRestore = { navController.navigate(RestoreRoute) },
            openHistory = { navController.navigate(HistoryRoute) },
            openLegal = { navController.navigate(LegalDocumentRoute(it)) },
            openContacts = { navController.navigate(DeveloperContactsRoute) },
            openLicences = { navController.navigate(LicencesRoute) },
            openDiagnostics = { navController.navigate(DiagnosticsRoute) }
        ),
        onRestart = onRestart
    )
    historyScreen(navigation)
    diagnosticsScreen(navigation)
    aboutScreens(
        navigation = navigation,
        licences = R.raw.aboutlibraries,
        onOpenLicence = { id -> navController.navigate(LicenceRoute(id)) }
    )
}

private fun taskTitles(sectionName: (CommonSection) -> Int) = TaskTitles(
    tasks = sectionName(CommonSection.TASKS),
    contacts = sectionName(CommonSection.CONTACTS),
    items = sectionName(CommonSection.ITEMS),
    locations = sectionName(CommonSection.LOCATIONS)
)

private fun locationTitles(sectionName: (CommonSection) -> Int) = LocationTitles(
    locations = sectionName(CommonSection.LOCATIONS),
    items = sectionName(CommonSection.ITEMS),
    tasks = sectionName(CommonSection.TASKS),
    contacts = sectionName(CommonSection.CONTACTS),
    categories = sectionName(CommonSection.CATEGORIES)
)

private fun NavHostController.createContact(name: String, fromPhone: Boolean) =
    navigate(ContactFormRoute(pickedName = name, fromPhone = fromPhone, returnsContact = true))

private fun NavHostController.openExport() = navigate(ExportRoute) { launchSingleTop = true }

private fun NavHostController.sectionNavigation() = SectionNavigation(
    onBack = { popBackStack() },
    onHome = { popBackStack(HomeRoute, inclusive = false) }
)

private fun NavHostController.contactsNavigation(section: SectionNavigation) = ContactsNavigation(
    section = section,
    openContact = { id -> navigate(ContactFormRoute(contactId = id)) },
    openCopiedContact = { id, name, phone ->
        navigate(ContactFormRoute(id, name, phone)) { popUpTo<ContactFormRoute> { inclusive = true } }
    },
    openGroup = { id -> navigate(GroupFormRoute(groupId = id)) },
    openExport = ::openExport,
    returnContact = ::returnContact
)

private fun CommonSection.route(): Any = when (this) {
    CommonSection.ITEMS -> RecordsRoute
    CommonSection.TASKS -> TasksRoute
    CommonSection.CONTACTS -> ContactsRoute
    CommonSection.GROUPS -> GroupsRoute
    CommonSection.CATEGORIES -> CategoriesRoute
    CommonSection.LOCATIONS -> LocationsRoute
    CommonSection.SETTINGS -> SettingsRoute()
}
