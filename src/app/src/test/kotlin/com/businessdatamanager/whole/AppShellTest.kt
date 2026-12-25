package com.businessdatamanager.whole

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import com.businessdatamanager.core.l10n.R as L10n
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.ui.section.sectionName
import com.businessdatamanager.whole.OpenedApp.Companion.string
import com.github.takahirom.roborazzi.captureRoboImage
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Start, navigation and process death of the whole app (claude/main/ui.md, *Navigation*). */
@HiltAndroidTest
class AppShellTest : WholeAppTest() {
    @Test
    fun theAppOpensOnTheMainPage() {
        openAfterOnboarding()
        CommonSection.entries.forEach { app.waitForText(domain.sectionName(it)) }
    }

    @Test
    fun everySectionOpensAndHomeLeadsBack() {
        openAfterOnboarding()
        CommonSection.entries.forEach { section ->
            app.waitForMainPage()
            app.tap(domain.sectionName(section))
            app.waitForSection(section)
            app.tapIcon(L10n.string.common_action_home)
        }
        app.waitForMainPage()
    }

    @Test
    fun backLeadsOnePageUpAndHomeToTheMainPage() {
        openAfterOnboarding()
        app.tap(domain.sectionName(CommonSection.CONTACTS))
        app.waitForSection(CommonSection.CONTACTS)
        app.tap(L10n.string.common_action_add_new)
        app.waitUntilGone(hasText(string(L10n.string.common_action_add_new)))
        app.back()
        app.waitForSection(CommonSection.CONTACTS)
        app.tapIcon(L10n.string.common_back)
        app.waitForMainPage()
        app.back()
        app.waitUntil { app.activity.isFinishing }
        assertTrue("Back on the main page leaves the app", app.activity.isFinishing)
    }

    @Test
    fun theOpenPageAndTheWayBackSurviveProcessDeath() {
        openAfterOnboarding()
        app.tap(domain.sectionName(CommonSection.TASKS))
        app.waitForSection(CommonSection.TASKS)
        app.endProcessAndReopen()
        app.waitForSection(CommonSection.TASKS)
        app.back()
        app.waitForMainPage()
    }

    @Test
    fun mainPage() = capture("shell_main")

    @Test
    fun mainPageDark() {
        RuntimeEnvironment.setQualifiers("+night")
        capture("shell_main_dark")
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun mainPageRtl() = capture("shell_main_rtl")

    @Test
    fun mainPageFont2x() {
        RuntimeEnvironment.setFontScale(2f)
        capture("shell_main_font_2x")
    }

    private fun capture(name: String) {
        onlyInMaster()
        openAfterOnboarding()
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    }

    /** A page below the main page has the section's name as its title, and Home. */
    private fun OpenedApp.waitForSection(section: CommonSection) {
        waitFor(hasContentDescription(string(L10n.string.common_action_home)))
        waitForText(domain.sectionName(section))
    }
}
