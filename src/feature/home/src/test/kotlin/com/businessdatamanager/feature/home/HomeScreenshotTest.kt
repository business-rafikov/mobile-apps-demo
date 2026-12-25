package com.businessdatamanager.feature.home

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.section.illustration
import com.businessdatamanager.core.ui.theme.BrandConfig
import com.businessdatamanager.core.ui.theme.withFont
import com.businessdatamanager.feature.home.navigation.sectionEntries
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The main page in both icon styles, in dark, RTL and at the largest font scale, and a section without screens yet
 * (claude/dev/testing.md). The app name is a fixed sample; the real one comes from the branding layers.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class HomeScreenshotTest {
    private val capture = ScreenCapture("home_")

    @Test
    fun home() = capture("home") { Home() }

    @Test
    fun homeDark() = capture("home_dark", night = true) { Home() }

    @Test
    fun homeRtl() = capture("home_rtl", rtl = true) { Home() }

    @Test
    fun homeLargestFont() = capture("home_font_2x", fontScale = 2f) { Home() }

    @Test
    fun homeBlackAndWhite() = capture("home_black_and_white", multicolored = false) { Home() }

    @Test
    fun homeBlackAndWhiteDark() = capture("home_black_and_white_dark", night = true, multicolored = false) { Home() }

    @Test
    fun homeWithDomainSections() = capture("home_domain_sections") {
        Home(
            listOf(
                SectionEntry("Sample one", Illustration.CHAT.icon, isMain = true) {},
                SectionEntry("Sample two", Illustration.SAVE.icon, isMain = false) {}
            )
        )
    }

    /** Another look, as a domain may define it; the icon stands for a logo. */
    @Test
    fun homeWithBrand() = capture(
        "home_brand",
        brand = BrandConfig(
            lightColors = lightColorScheme(primary = BRAND_COLOR, secondaryContainer = BRAND_CONTAINER),
            typography = Typography().withFont(FontFamily.Serif),
            shapes = Shapes(medium = CutCornerShape(12.dp)),
            logo = Illustration.CHAT.icon.color
        )
    ) { Home() }

    @Test
    fun homeLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("home_$tag", rtl = tag == "ar") { Home() }
    }

    @Composable
    private fun Home(domain: List<SectionEntry> = emptyList()) {
        val names = mapOf(
            CommonSection.ITEMS to R.string.home_section_items,
            CommonSection.TASKS to R.string.home_section_tasks,
            CommonSection.CONTACTS to R.string.home_section_contacts,
            CommonSection.GROUPS to R.string.home_section_groups,
            CommonSection.CATEGORIES to R.string.home_section_categories,
            CommonSection.LOCATIONS to R.string.home_section_locations,
            CommonSection.SETTINGS to R.string.home_section_settings
        )
        HomeScreen(
            title = APP_NAME,
            newItemName = stringResource(R.string.home_action_new_item),
            sections = sectionEntries(
                common = CommonSection.entries.map {
                    SectionEntry(stringResource(names.getValue(it)), it.illustration.icon, it.isMain) {}
                },
                domain = domain
            ),
            onNewItem = {}
        )
    }

    private companion object {
        const val APP_NAME = "Business Data Manager"
        val BRAND_COLOR = Color(0xFF00695C)
        val BRAND_CONTAINER = Color(0xFFB2DFDB)

        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")
    }
}
