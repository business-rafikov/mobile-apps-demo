package com.businessdatamanager.feature.onboarding

import androidx.compose.runtime.Composable
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.legal.LegalDocument
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The onboarding screens in light and dark, RTL and at the largest font scale (claude/dev/testing.md). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class OnboardingScreenshotTest {
    private val capture = ScreenCapture("onboarding_")

    @Test
    fun language() = capture("language") { LanguageScreen(listOf("en", "de", "ar"), "en", onContinue = {}) }

    @Test
    fun languageDark() = capture("language_dark", night = true) {
        LanguageScreen(listOf("en", "de", "ar"), "de", onContinue = {})
    }

    @Test
    fun region() = capture("region") { RegionScreen("KE", onContinue = { _, _ -> }) }

    @Test
    fun regionUnknownDark() = capture("region_unknown_dark", night = true) {
        RegionScreen(null, onContinue = { _, _ -> })
    }

    @Test
    fun regionRtlLargestFont() = capture("region_rtl_font_2x", rtl = true, fontScale = 2f) {
        RegionScreen("KE", onContinue = { _, _ -> })
    }

    @Test
    fun adultRtl() = capture("adult_rtl", rtl = true) { AdultScreen(onAnswer = {}) }

    @Test
    fun terms() = capture("terms") { TermsContent() }

    @Test
    fun termsLargestFont() = capture("terms_font_2x", fontScale = 2f) { TermsContent() }

    @Test
    fun termsRtlDark() = capture("terms_rtl_dark", rtl = true, night = true) { TermsContent() }

    @Test
    fun encryptionNotice() = capture("encryption") { EncryptionNoticeScreen(onTurnOn = {}, onNotNow = {}) }

    @Test
    fun encryptionNoticeDark() = capture("encryption_dark", night = true) {
        EncryptionNoticeScreen(onTurnOn = {}, onNotNow = {})
    }

    @Test
    fun encryptionNoticeLargestFont() = capture("encryption_font_2x", fontScale = 2f) {
        EncryptionNoticeScreen(onTurnOn = {}, onNotNow = {})
    }

    @Test
    fun encryptionNoticeLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("encryption_$tag", rtl = tag == "ar") { EncryptionNoticeScreen(onTurnOn = {}, onNotNow = {}) }
    }

    @Composable
    private fun TermsContent() = TermsScreen(
        isUpdate = false,
        documents = listOf(LegalDocument.TERMS, LegalDocument.PRIVACY),
        opened = setOf(LegalDocument.TERMS),
        onOpen = {},
        onAccept = {}
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")
    }
}
