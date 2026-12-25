package com.businessdatamanager.feature.settings.navigation

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.share.ContactIntents
import com.businessdatamanager.core.ui.legal.LegalDocument
import com.businessdatamanager.core.ui.legal.LegalDocumentText
import com.businessdatamanager.core.ui.legal.rememberLegalDocument
import com.businessdatamanager.core.ui.legal.title
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import com.businessdatamanager.feature.settings.about.DeveloperContactsScreen
import com.businessdatamanager.feature.settings.about.LicenceScreen
import com.businessdatamanager.feature.settings.about.Licences
import com.businessdatamanager.feature.settings.about.LicencesScreen
import com.businessdatamanager.feature.settings.about.LicensedItem
import com.businessdatamanager.feature.settings.about.rememberOutsideLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Settings → About → one legal document. */
@Serializable
data class LegalDocumentRoute(val document: LegalDocument)

/** Settings → About → Developer contacts. */
@Serializable
data object DeveloperContactsRoute

/** Settings → About → Open-source licenses. */
@Serializable
data object LicencesRoute

/** One library or asset of the licenses page. */
@Serializable
data class LicenceRoute(val id: String)

/**
 * The pages of the About section.
 *
 * @param licences the licence data that the build of the app generates
 */
fun NavGraphBuilder.aboutScreens(
    navigation: SectionNavigation,
    @RawRes licences: Int,
    onOpenLicence: (id: String) -> Unit
) {
    composable<LegalDocumentRoute> { LegalPage(it.toRoute<LegalDocumentRoute>().document, navigation) }
    composable<DeveloperContactsRoute> { DeveloperContacts(navigation) }
    composable<LicencesRoute> {
        LicencesScreen(rememberLicences(licences), navigation, onOpen = { onOpenLicence(it.id) })
    }
    composable<LicenceRoute> { Licence(licences, it.toRoute<LicenceRoute>().id, navigation) }
}

@Composable
private fun LegalPage(document: LegalDocument, navigation: SectionNavigation) {
    val blocks = rememberLegalDocument(document)
    SectionScaffold(stringResource(document.title), navigation) { padding ->
        LegalDocumentText(blocks, Modifier.padding(padding))
    }
}

/** `null` while the list, which has more than a hundred entries, is read. */
@Composable
private fun rememberLicences(@RawRes data: Int): List<LicensedItem>? {
    val context = LocalContext.current
    val items by produceState<List<LicensedItem>?>(null, data) {
        value = withContext(Dispatchers.IO) { Licences.load(context, data) }
    }
    return items
}

@Composable
private fun Licence(@RawRes data: Int, id: String, navigation: SectionNavigation) {
    val snackbar = remember { SnackbarHostState() }
    val open = rememberOutsideLink(snackbar)
    val item = rememberLicences(data)?.firstOrNull { it.id == id } ?: return
    LicenceScreen(item, navigation, snackbar, onOpenLink = { open(ContactIntents.web(it), it) })
}

@Composable
private fun DeveloperContacts(navigation: SectionNavigation) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val open = rememberOutsideLink(snackbar)
    val appName = remember(context) { context.applicationInfo.loadLabel(context.packageManager).toString() }
    val subject = stringResource(R.string.about_contacts_subject, appName)
    val contacts = remember {
        ContactIntents.contacts(
            whatsapp = DomainProperties.DEVELOPER_WHATSAPP,
            telegram = DomainProperties.DEVELOPER_TELEGRAM,
            email = DomainProperties.SUPPORT_EMAIL
        )
    }
    DeveloperContactsScreen(contacts, navigation, snackbar) { open(ContactIntents.intent(it, subject), it.label) }
}
