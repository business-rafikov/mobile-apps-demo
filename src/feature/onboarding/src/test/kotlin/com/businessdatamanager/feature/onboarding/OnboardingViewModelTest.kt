package com.businessdatamanager.feature.onboarding

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.ui.legal.LegalDocument
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Currency
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class OnboardingViewModelTest {
    private val store = FakeStore()
    private val saved = SavedStateHandle()
    private val now = Instant.parse("2026-01-01T10:00:00Z")

    private fun viewModel(handle: SavedStateHandle = saved) =
        OnboardingViewModel(store, handle, Clock.fixed(now, ZoneOffset.UTC), CURRENT, FakeDiagnostics()).also { idle() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun OnboardingViewModel.active() = state.value as OnboardingState.Active

    @Test
    fun firstLaunchGoesThroughEveryScreen() {
        val vm = viewModel()
        assertEquals(OnboardingStep.LANGUAGE, vm.active().step)
        vm.showRegion()
        assertEquals(OnboardingStep.REGION, vm.active().step)
        vm.regionChosen("KE", KES)
        idle()
        assertEquals(listOf("KE" to KES), store.regions)
        assertEquals(OnboardingStep.ADULT, vm.active().step)
        vm.adultAnswered(true)
        assertEquals(OnboardingStep.TERMS, vm.active().step)
        vm.open(LegalDocument.TERMS)
        vm.closeDocument()
        vm.open(LegalDocument.PRIVACY)
        assertEquals(setOf(LegalDocument.TERMS, LegalDocument.PRIVACY), vm.active().opened)
        vm.accept("en")
        idle()
        assertEquals(listOf(CURRENT to "en"), store.accepted)
        assertEquals(OnboardingStep.ENCRYPTION, vm.active().step)
        vm.notNow()
        assertEquals(OnboardingState.Done, vm.state.value)
        assertEquals(emptyList<Instant>(), store.encryption)
    }

    @Test
    fun anAnswerThatCannotBeSavedCanBeGivenAgain() {
        val vm = viewModel()
        vm.showRegion()
        store.error = IOException("failed")
        vm.regionChosen("KE", KES)
        idle()
        assertEquals(OnboardingStep.REGION, vm.active().step)
        assertEquals(store.error, vm.active().failure)
        assertEquals(false, vm.active().busy)

        store.error = null
        vm.failureRead()
        assertEquals(null, vm.active().failure)
        vm.regionChosen("KE", KES)
        idle()
        assertEquals(OnboardingStep.ADULT, vm.active().step)
    }

    @Test
    fun aSecondContinueOfTheRegionWhileTheFirstRunsIsIgnored() {
        val vm = viewModel()
        vm.showRegion()
        val gate = CompletableDeferred<Unit>().also { store.gate = it }

        vm.regionChosen(null, KES)
        vm.regionChosen("DE", KES)
        gate.complete(Unit)
        idle()

        assertEquals(listOf(null to KES), store.regions)
        assertEquals(OnboardingStep.ADULT, vm.active().step)
    }

    @Test
    fun aSecondAcceptWhileTheFirstRunsIsIgnored() {
        val vm = viewModel()
        vm.showAdultQuestion()
        vm.adultAnswered(true)
        val gate = CompletableDeferred<Unit>().also { store.gate = it }

        vm.accept("en")
        assertEquals(true, vm.active().busy)
        vm.accept("en")
        gate.complete(Unit)
        idle()

        assertEquals(listOf(CURRENT to "en"), store.accepted)
        assertEquals(false, vm.active().busy)
    }

    @Test
    fun aSecondTurnOnWhileTheFirstRunsIsIgnored() {
        val vm = viewModel()
        vm.showAdultQuestion()
        vm.adultAnswered(true)
        vm.accept("en")
        idle()
        val gate = CompletableDeferred<Unit>().also { store.gate = it }

        vm.turnOnEncryption()
        vm.turnOnEncryption()
        gate.complete(Unit)
        idle()

        assertEquals(listOf(now), store.encryption)
    }

    @Test
    fun notAdultCanGoBackButNotForward() {
        val vm = viewModel()
        vm.showAdultQuestion()
        vm.adultAnswered(false)
        assertEquals(OnboardingStep.NOT_ADULT, vm.active().step)
        vm.showAdultQuestion()
        assertEquals(OnboardingStep.ADULT, vm.active().step)
    }

    @Test
    fun turningOnEncryptionPassesTheConfirmationTime() {
        val vm = viewModel()
        vm.showAdultQuestion()
        vm.adultAnswered(true)
        vm.accept("en")
        idle()
        vm.turnOnEncryption()
        idle()
        assertEquals(listOf(now), store.encryption)
        assertEquals(OnboardingState.Done, vm.state.value)
    }

    @Test
    fun updatedDocumentsShowOnlyTheTerms() {
        store.version = "terms=0.9;privacy=1.0"
        val vm = viewModel()
        assertEquals(OnboardingStep.TERMS, vm.active().step)
        assertEquals(true, vm.active().isUpdate)
        vm.accept("de")
        idle()
        assertEquals(OnboardingState.Done, vm.state.value)
    }

    @Test
    fun currentAcceptanceShowsNothing() {
        store.version = CURRENT
        assertEquals(OnboardingState.Done, viewModel().state.value)
    }

    @Test
    fun progressSurvivesRecreation() {
        val first = viewModel()
        first.showAdultQuestion()
        first.adultAnswered(true)
        first.open(LegalDocument.TERMS)

        val restored = viewModel(saved)
        assertEquals(OnboardingStep.TERMS, restored.active().step)
        assertEquals(setOf(LegalDocument.TERMS), restored.active().opened)
    }

    private class FakeStore : OnboardingStore {
        var version: String? = null
        val accepted = mutableListOf<Pair<String, String>>()
        val regions = mutableListOf<Pair<String?, Currency>>()
        val encryption = mutableListOf<Instant>()

        /** While set, writes wait for it, like a slow database. */
        var gate: CompletableDeferred<Unit>? = null
        var error: IOException? = null

        override suspend fun acceptedVersion(): String? = version

        override suspend fun saveRegion(region: String?, currency: Currency) {
            gate?.await()
            error?.let { throw it }
            regions += region to currency
        }

        override suspend fun accept(docsVersion: String, language: String) {
            gate?.await()
            accepted += docsVersion to language
            version = docsVersion
        }

        override suspend fun turnOnEncryption(confirmedAt: Instant) {
            gate?.await()
            encryption += confirmedAt
        }
    }

    private companion object {
        const val CURRENT = "terms=1.0;privacy=1.0"
        val KES: Currency = Currency.getInstance("KES")
    }
}
