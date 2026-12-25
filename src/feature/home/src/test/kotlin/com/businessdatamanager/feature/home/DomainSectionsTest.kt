package com.businessdatamanager.feature.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.DomainSection
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.section.DomainSectionScreen
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import com.businessdatamanager.core.ui.section.sectionName
import com.businessdatamanager.feature.home.navigation.DomainSectionRoute
import com.businessdatamanager.feature.home.navigation.HomeRoute
import com.businessdatamanager.feature.home.navigation.domainSections
import com.businessdatamanager.feature.home.navigation.homeScreen
import com.businessdatamanager.feature.home.navigation.sectionScreens
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A sample domain with a section of its own (claude/main/ui.md, *Domain sections and names*). */
@RunWith(RobolectricTestRunner::class)
class DomainSectionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val section = DomainSection("sample", TextRes(R.string.form_messenger_kind_id), Illustration.CHAT.icon)
    private val screen = DomainSectionScreen("sample") { navigation ->
        SectionScaffold("Sample title", navigation) { padding ->
            Text("Sample content", Modifier.padding(padding))
        }
    }

    @Test
    fun theSectionOpensItsScreenAndHomeReturns() {
        val domain = Domain(listOf(section))
        compose.setContent {
            val controller = rememberNavController()
            NavHost(controller, startDestination = HomeRoute) {
                homeScreen(
                    title = R.string.home_section_items,
                    newItemName = R.string.home_action_new_item,
                    sectionName = { common: CommonSection -> domain.sectionName(common) },
                    onNewItem = {},
                    onOpen = {},
                    domainSections = domain.sections,
                    onOpenDomainSection = { controller.navigate(DomainSectionRoute(it.id)) },
                    notice = {}
                )
                val back = { controller.popBackStack(HomeRoute, inclusive = false) }
                domainSections(
                    domain.sectionScreens(setOf(screen)),
                    SectionNavigation(onBack = { back() }, onHome = { back() })
                )
            }
        }
        compose.onNodeWithText("ID").performScrollTo().performClick()
        compose.onNodeWithText("Sample content").assertIsDisplayed()
        compose.onNodeWithContentDescription("Home").performClick()
        // The main page keeps its scroll position.
        compose.onNodeWithText("ID").assertIsDisplayed()
        compose.onNodeWithText("Sample content").assertDoesNotExist()
    }

    @Test
    fun everySectionNeedsExactlyOneScreen() {
        assertTrue(Domain(emptyList()).sectionScreens(emptySet()).isEmpty())
        listOf(
            Domain(listOf(section)) to emptySet(),
            Domain(emptyList()) to setOf(screen),
            Domain(listOf(section)) to setOf(screen, DomainSectionScreen("sample") {})
        ).forEach { (domain, screens) ->
            assertThrows(IllegalStateException::class.java) { domain.sectionScreens(screens) }
        }
    }

    private class Domain(override val sections: List<DomainSection>) : DomainConfig {
        override val domainId = "test"
        override val fields = emptyList<Nothing>()
        override val calculations = emptyList<Nothing>()
        override val exportProfiles = emptyMap<ExportFormat, ExportProfile>()
        override val retentionDateField = null
        override val photoPolicy = PhotoPolicy.NONE
        override val audioPolicy = null
        override val listFields = emptyList<Nothing>()
        override val sortOptions = emptyList<Nothing>()
        override val filters = emptyList<Nothing>()
        override val searchFields = emptyList<Nothing>()
    }
}
