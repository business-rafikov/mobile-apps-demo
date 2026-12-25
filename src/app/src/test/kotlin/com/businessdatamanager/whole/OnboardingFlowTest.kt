package com.businessdatamanager.whole

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import com.businessdatamanager.core.l10n.R as L10n
import com.businessdatamanager.core.model.config.LegalDocs
import com.businessdatamanager.whole.OpenedApp.Companion.string
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first launch up to the main page (claude/main/privacy-legal.md, *Adults only*). */
@HiltAndroidTest
class OnboardingFlowTest : WholeAppTest() {
    @Test
    fun theFirstLaunchLeadsToTheMainPageOnce() {
        app.open()
        goToTerms()
        // A domain may have a further document.
        val documents = listOf(
            L10n.string.about_legal_terms,
            L10n.string.about_legal_privacy,
            L10n.string.about_legal_addendum
        ).filter { compose.onAllNodes(hasText(string(it)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(documents.size >= 2)
        documents.forEach { document ->
            accept().assertIsNotEnabled()
            app.tap(document)
            app.waitUntilGone(ACCEPT)
            app.tapIcon(L10n.string.common_back)
        }
        accept().assertIsEnabled()
        assertNull("nothing is accepted before Accept", accepted())
        app.tap(L10n.string.onboarding_terms_accept)
        app.waitForText(L10n.string.onboarding_encryption_title)
        assertEquals(LegalDocs.VERSION, accepted()?.docsVersion)
        app.tap(L10n.string.onboarding_encryption_not_now)
        app.waitForMainPage()

        app.close()
        app.open()
        app.waitForMainPage()
    }

    @Test
    fun withoutTheAgeConfirmationTheAppStaysClosed() {
        app.open()
        goToAgeQuestion()
        app.tap(L10n.string.onboarding_adult_no)
        app.waitForText(L10n.string.onboarding_not_adult_title)
        app.tap(L10n.string.onboarding_close_app)
        app.waitUntil { app.activity.isFinishing }
        assertNull(accepted())
    }

    @Test
    fun theStepSurvivesProcessDeath() {
        app.open()
        goToTerms()
        app.endProcessAndReopen()
        accept().assertIsNotEnabled()
    }

    private fun goToAgeQuestion() {
        app.waitForText(L10n.string.onboarding_language_title)
        app.tap(L10n.string.onboarding_continue)
        app.waitForText(L10n.string.onboarding_region_title)
        app.tap(L10n.string.onboarding_continue)
        app.waitForText(L10n.string.onboarding_adult_title)
    }

    private fun goToTerms() {
        goToAgeQuestion()
        app.tap(L10n.string.onboarding_adult_yes)
        app.waitForText(L10n.string.onboarding_terms_title)
    }

    private fun accept() = app.waitFor(ACCEPT)

    private fun accepted() = runBlocking { terms.latest() }

    private companion object {
        val ACCEPT by lazy { hasText(string(L10n.string.onboarding_terms_accept)) and hasClickAction() }
    }
}
