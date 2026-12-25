package com.businessdatamanager.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.model.config.LegalDocs
import com.businessdatamanager.core.ui.legal.LegalDocument
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.util.Currency
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The screens of onboarding, in order (claude/main/privacy-legal.md, *Adults only*). */
internal enum class OnboardingStep { LANGUAGE, REGION, ADULT, NOT_ADULT, TERMS, ENCRYPTION }

internal sealed interface OnboardingState {
    data object Loading : OnboardingState

    /** Nothing to show: the current legal documents are accepted. */
    data object Done : OnboardingState

    /**
     * @property isUpdate the legal documents changed since the last acceptance: only the terms are shown again
     * @property opened the documents the user has opened; Accept needs all of them
     * @property reading the document shown full screen, if any
     * @property busy Continue, Accept or Turn on is running: its button is disabled and a second start is ignored
     *   (claude/features/progress-feedback.md, *Double-activation guard*)
     * @property failure why the last answer could not be saved, until the user has read it
     */
    data class Active(
        val step: OnboardingStep,
        val isUpdate: Boolean,
        val opened: Set<LegalDocument> = emptySet(),
        val reading: LegalDocument? = null,
        val busy: Boolean = false,
        val failure: Exception? = null
    ) : OnboardingState
}

/**
 * First-launch onboarding and re-acceptance of updated legal documents (claude/main/privacy-legal.md, *Adults only*;
 * claude/main/legal-texts.md, *Versioning & acceptance*). The progress survives process death and the activity
 * recreation of a language change ([SavedStateHandle]).
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per action of the onboarding screens.
internal class OnboardingViewModel(
    private val store: OnboardingStore,
    private val saved: SavedStateHandle,
    private val clock: Clock,
    private val docsVersion: String,
    private val diagnostics: Diagnostics
) : ViewModel() {
    @Inject
    constructor(store: OnboardingStore, saved: SavedStateHandle, diagnostics: Diagnostics) :
        this(store, saved, Clock.systemUTC(), LegalDocs.VERSION, diagnostics)

    private val mutableState = MutableStateFlow<OnboardingState>(OnboardingState.Loading)
    val state: StateFlow<OnboardingState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch { mutableState.value = initialState() }
    }

    /** After the language screen; the caller applies the language afterwards. */
    fun showRegion() = go(OnboardingStep.REGION)

    /** Stores the chosen country ([region]; `null` = the system's) and currency and goes on. */
    fun regionChosen(region: String?, currency: Currency) {
        val current = mutableState.value as? OnboardingState.Active ?: return
        if (current.busy || current.step != OnboardingStep.REGION) return
        save({ store.saveRegion(region, currency) }) { go(OnboardingStep.ADULT) }
    }

    /** Back from the "adults only" screen. */
    fun showAdultQuestion() = go(OnboardingStep.ADULT)

    fun adultAnswered(isAdult: Boolean) = go(if (isAdult) OnboardingStep.TERMS else OnboardingStep.NOT_ADULT)

    fun open(document: LegalDocument) = update { it.copy(opened = it.opened + document, reading = document) }

    fun closeDocument() = update { it.copy(reading = null) }

    /** Records the acceptance with the language the documents were shown in. */
    fun accept(language: String) {
        val current = mutableState.value as? OnboardingState.Active ?: return
        if (current.busy || current.step != OnboardingStep.TERMS) return
        save({ store.accept(docsVersion, language) }) {
            if (current.isUpdate) finish() else go(OnboardingStep.ENCRYPTION)
        }
    }

    /**
     * Called after the user confirmed the "Allow encryption" dialog from the onboarding notice
     * ([OnboardingStore.turnOnEncryption]).
     */
    fun turnOnEncryption() {
        val current = mutableState.value as? OnboardingState.Active ?: return
        if (current.busy || current.step != OnboardingStep.ENCRYPTION) return
        save({ store.turnOnEncryption(clock.instant()) }, ::finish)
    }

    fun notNow() = finish()

    fun failureRead() = update { it.copy(failure = null) }

    /** The step stays when its answer cannot be saved, so that the user can try again. */
    private fun save(answer: suspend () -> Unit, next: () -> Unit) {
        update { it.copy(busy = true, failure = null) }
        viewModelScope.launch {
            val error = diagnostics.attempt(ERROR_SAVE, CONTEXT, answer)
            if (error == null) next() else update { it.copy(busy = false, failure = error) }
        }
    }

    private suspend fun initialState(): OnboardingState {
        val savedStep = saved.get<String>(KEY_STEP)?.let { name ->
            OnboardingStep.entries.firstOrNull { it.name == name }
        }
        val accepted = store.acceptedVersion()
        val isUpdate = accepted != null && accepted != docsVersion
        val step = when {
            savedStep != null -> savedStep
            accepted == null -> OnboardingStep.LANGUAGE
            isUpdate -> OnboardingStep.TERMS
            else -> return OnboardingState.Done
        }
        val opened = saved.get<ArrayList<String>>(KEY_OPENED).orEmpty()
            .mapNotNull { name -> LegalDocument.entries.firstOrNull { it.name == name } }.toSet()
        return OnboardingState.Active(step, saved[KEY_UPDATE] ?: isUpdate, opened).also(saved::store)
    }

    private fun go(step: OnboardingStep) = update { it.copy(step = step, reading = null, busy = false) }

    private fun update(change: (OnboardingState.Active) -> OnboardingState.Active) {
        val current = mutableState.value as? OnboardingState.Active ?: return
        mutableState.value = change(current).also(saved::store)
    }

    private fun finish() {
        saved.clearOnboarding()
        mutableState.value = OnboardingState.Done
    }
}

private const val ERROR_SAVE = "onboarding.save_failed"
private const val CONTEXT = "onboarding"
private const val KEY_STEP = "onboarding_step"
private const val KEY_UPDATE = "onboarding_update"
private const val KEY_OPENED = "onboarding_opened"

private fun SavedStateHandle.store(state: OnboardingState.Active) {
    this[KEY_STEP] = state.step.name
    this[KEY_UPDATE] = state.isUpdate
    this[KEY_OPENED] = ArrayList(state.opened.map { it.name })
}

private fun SavedStateHandle.clearOnboarding() {
    remove<String>(KEY_STEP)
    remove<Boolean>(KEY_UPDATE)
    remove<ArrayList<String>>(KEY_OPENED)
}
