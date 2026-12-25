package com.businessdatamanager.whole

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.businessdatamanager.core.forms.RecordDrafts
import com.businessdatamanager.core.l10n.R as L10n
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.ui.section.newItemName
import com.businessdatamanager.core.ui.section.sectionName
import com.businessdatamanager.whole.OpenedApp.Companion.string
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The item form from the main page to the Items list (claude/features/capture.md, *Item form* and *Drafts*). */
@HiltAndroidTest
class ItemFormFlowTest : WholeAppTest() {
    @Inject
    lateinit var drafts: RecordDrafts

    /** Master's only required field, which is also the headline in the Items list. */
    private val title: String by lazy {
        string(L10n.string.form_label_required, string(domain.fields.single { it.required }.label.resId))
    }

    @Before
    fun masterOnly() = onlyInMaster()

    @Test
    fun aNewItemIsSavedAndListed() {
        openAfterOnboarding()
        app.tap(domain.newItemName())
        app.tap(L10n.string.capture_action_save)
        app.waitForText(L10n.string.form_error_required)

        app.type(title, FIRST)
        app.tap(L10n.string.capture_action_save)
        app.waitForText(L10n.string.capture_saved)
        app.waitUntilGone(hasText(FIRST))

        app.tapIcon(L10n.string.common_action_home)
        app.tap(domain.sectionName(CommonSection.ITEMS))
        app.waitFor(hasText(FIRST, substring = true))
        assertNull("the draft goes with the save", newestDraft())
    }

    @Test
    fun anItemAddedAndChangedFromTheListLeadsBackToIt() {
        openAfterOnboarding()
        app.tap(domain.sectionName(CommonSection.ITEMS))
        app.tap(L10n.string.common_action_add_new)
        app.type(title, FIRST)
        app.tap(L10n.string.capture_action_save)
        app.waitForText(L10n.string.common_action_add_new)

        app.tap(FIRST)
        app.waitFor(titleFieldWith(FIRST))
        app.type(title, SECOND)
        app.tap(L10n.string.capture_action_save)
        app.waitForText(L10n.string.common_action_add_new)
        app.waitFor(hasText(SECOND, substring = true))
    }

    @Test
    fun entriesSurviveProcessDeath() {
        openAfterOnboarding()
        app.tap(domain.newItemName())
        app.type(title, FIRST)
        app.endProcessAndReopen()
        app.waitFor(titleFieldWith(FIRST))
        app.tap(L10n.string.capture_action_save)
        app.waitForText(L10n.string.capture_saved)
    }

    @Test
    fun anUnsavedItemIsOfferedAgainAfterTheAppWasClosed() {
        openAfterOnboarding()
        app.tap(domain.newItemName())
        app.type(title, FIRST)
        app.passAutosaveTime()
        app.waitUntil { newestDraft() != null }
        app.close()

        app.open()
        app.tap(domain.newItemName())
        app.tap(L10n.string.capture_draft_resume)
        app.waitFor(titleFieldWith(FIRST))
        app.tap(L10n.string.capture_action_save)
        app.waitForText(L10n.string.capture_saved)
        assertNull("the draft goes with the save", newestDraft())
    }

    @Test
    fun leavingAsksAndDiscardingLeavesNothing() {
        openAfterOnboarding()
        app.tap(domain.newItemName())
        app.type(title, FIRST)
        app.passAutosaveTime()
        app.waitUntil { newestDraft() != null }

        app.back()
        app.tap(L10n.string.capture_unsaved_keep)
        app.waitFor(titleFieldWith(FIRST)).assertTextContains(FIRST)
        app.back()
        app.tap(L10n.string.capture_unsaved_discard)
        app.waitForMainPage()
        app.waitUntil { newestDraft() == null }
    }

    private fun titleFieldWith(text: String): SemanticsMatcher = hasSetTextAction() and hasText(title) and hasText(text)

    private fun newestDraft() = runBlocking { drafts.newest(exceptRecordId = "") }

    private companion object {
        const val FIRST = "Garden bench"
        const val SECOND = "Two of "
    }
}
