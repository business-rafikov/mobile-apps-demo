package com.businessdatamanager.feature.settings.about

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import com.businessdatamanager.core.share.ContactIntents
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.section.SectionNavigation
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pages of the About section (claude/dev/testing.md); the contacts and licences are invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class AboutScreenshotTest {
    private val capture = ScreenCapture("about_")

    private val navigation = SectionNavigation(onBack = {}, onHome = {})

    @Test
    fun contacts() = capture("contacts") { Contacts() }

    @Test
    fun contactsDark() = capture("contacts_dark", night = true) { Contacts() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun contactsRtl() = capture("contacts_rtl", rtl = true) { Contacts() }

    @Test
    fun contactsFont2x() = capture("contacts_font_2x", fontScale = 2f) { Contacts() }

    @Test
    fun contactsWithoutWhatsapp() = capture("contacts_no_whatsapp") { Contacts(whatsapp = "") }

    @Composable
    private fun Contacts(whatsapp: String = "example.support") = DeveloperContactsScreen(
        contacts = ContactIntents.contacts(whatsapp, "example_support", "support@example.com"),
        navigation = navigation,
        snackbar = SnackbarHostState(),
        onOpen = {}
    )

    @Test
    fun licences() = capture("licences") { LicencesScreen(ITEMS, navigation, onOpen = {}) }

    @Test
    fun licencesDark() = capture("licences_dark", night = true) { LicencesScreen(ITEMS, navigation, onOpen = {}) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun licencesRtl() = capture("licences_rtl", rtl = true) { LicencesScreen(ITEMS, navigation, onOpen = {}) }

    @Test
    fun licencesFont2x() = capture("licences_font_2x", fontScale = 2f) {
        LicencesScreen(ITEMS, navigation, onOpen = {})
    }

    @Test
    fun licenceText() = capture("licence_text") { Licence(ITEMS[0]) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun licenceLinksRtl() = capture("licence_links_rtl", rtl = true) { Licence(ITEMS[1]) }

    @Test
    fun clearDiagnostics() = capture("clear_diagnostics") { ClearDiagnosticsDialog(onConfirm = {}, onDismiss = {}) }

    @Composable
    private fun Licence(item: LicensedItem) = LicenceScreen(item, navigation, SnackbarHostState(), onOpenLink = {})

    private companion object {
        val ITEMS = listOf(
            LicensedItem(
                id = "com.example:alpha",
                name = "Alpha",
                version = "1.2.3",
                website = "https://example.com/alpha",
                licences = listOf(
                    LicenceText("Sample licence", "Copyright (c) Example\n\nSample text.".repeat(3), null)
                )
            ),
            LicensedItem(
                id = "com.example:beta",
                name = "Beta",
                version = "4.5",
                website = null,
                licences = listOf(LicenceText("Other licence", null, "https://example.com/licence"))
            ),
            LicensedItem("asset-gamma", "Gamma icons", null, null, listOf(LicenceText("Sample licence", "Text", null)))
        )
    }
}
