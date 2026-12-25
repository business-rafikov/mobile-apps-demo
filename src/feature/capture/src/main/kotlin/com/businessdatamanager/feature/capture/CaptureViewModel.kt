package com.businessdatamanager.feature.capture

import android.database.SQLException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ItemDeleter
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.forms.AUTOSAVE_DELAY_MS
import com.businessdatamanager.core.forms.AttachmentCallbacks
import com.businessdatamanager.core.forms.AttachmentOwner
import com.businessdatamanager.core.forms.FormAttachments
import com.businessdatamanager.core.forms.MediaStaging
import com.businessdatamanager.core.forms.RecordDrafts
import com.businessdatamanager.core.forms.phoneSupport
import com.businessdatamanager.core.forms.rememberPhoneRegions
import com.businessdatamanager.core.media.AttachmentLimits
import com.businessdatamanager.core.media.AudioDevices
import com.businessdatamanager.core.media.PictureInput
import com.businessdatamanager.core.media.RecordAttachments
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormDrafts
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.FormInputsCodec
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.phone.PhoneSupport
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The item form the user is filling in.
 *
 * @property recordId the item's ID: the ID a new item will get, or the edited item's; also the owner of its draft
 * @property touched fields the user has left; their errors are shown (validation after the first blur)
 * @property saveAttempted a save was refused because of errors: all errors are shown
 * @property saving the save is running: Save and the inputs are disabled (double-activation guard)
 * @property resumable an unsaved draft from an earlier visit that the user may continue
 * @property staging the waiting photo and clip changes of an existing item; `null` for a new item
 * @property loading an existing item is being read
 * @property missing the edited item does not exist (any more)
 * @property categories the chosen categories of the item (`claude/data/common-db.md`, `item_categories`)
 * @property contacts the item's related contacts (`claude/data/common-db.md`, `item_contacts`)
 */
internal data class CaptureUiState(
    val inputs: Map<FieldId, FieldInput>,
    val recordId: String = RecordId.random().value,
    val touched: Set<FieldId> = emptySet(),
    val saveAttempted: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val resumable: ResumableDraft? = null,
    val staging: MediaStaging? = null,
    val loading: Boolean = false,
    val missing: Boolean = false,
    val categories: Set<String> = emptySet(),
    val contacts: Set<String> = emptySet()
) {
    /** Saving, or the item is not ready: Save is ignored. */
    val busy: Boolean get() = saving || loading || missing

    companion object {
        /** An empty form for a new record with a new ID. */
        fun fresh(reader: FormReader) = CaptureUiState(inputs = reader.emptyInputs())
    }
}

/** A draft left from an earlier visit, offered for resuming. */
internal data class ResumableDraft(val recordId: String, val updatedAt: Instant)

internal enum class CaptureEvent {
    /** A new item was saved; the form starts fresh for the next one. */
    SAVED,

    /** Saved; the form closes (an edit, or a new item opened from the Items list). */
    SAVED_AND_CLOSED,
    SAVE_FAILED,

    /** Not saved: the device storage is full. */
    STORAGE_FULL,
    DELETED,
    DELETE_FAILED
}

/**
 * The update form of an item (`claude/features/capture.md`, *Item form*): a form generated from the active domain's
 * fields, for a new item or an existing one ([ARG_RECORD_ID]). The inputs survive rotation, a language change and
 * process death ([SavedStateHandle]); changed entries are also autosaved as a draft, which is offered for resuming on
 * a later visit. Photos and clips of an existing item change only on Save ([MediaStaging]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions") // One handler per action of the form.
@HiltViewModel
internal class CaptureViewModel(
    config: DomainConfig,
    private val records: RecordStore,
    drafts: RecordDrafts,
    val phones: PhoneNumbers,
    private val settings: SettingsRepository,
    private val diagnostics: Diagnostics,
    stored: RecordAttachments,
    pictureInput: PictureInput,
    devices: AudioDevices,
    deleter: ItemDeleter,
    private val categoryLinks: ItemCategoryLinks,
    contactLinks: ItemContactLinks,
    private val saved: SavedStateHandle,
    private val clock: Clock,
    background: CoroutineDispatcher
) : ViewModel() {
    @Inject
    constructor(
        config: DomainConfig,
        records: RecordStore,
        drafts: RecordDrafts,
        phones: PhoneNumbers,
        settings: SettingsRepository,
        diagnostics: Diagnostics,
        attachments: RecordAttachments,
        pictureInput: PictureInput,
        devices: AudioDevices,
        deleter: ItemDeleter,
        categoryLinks: ItemCategoryLinks,
        contactLinks: ItemContactLinks,
        saved: SavedStateHandle
    ) : this(
        config,
        records,
        drafts,
        phones,
        settings,
        diagnostics,
        attachments,
        pictureInput,
        devices,
        deleter,
        categoryLinks,
        contactLinks,
        saved,
        Clock.systemUTC(),
        Dispatchers.Default
    )

    val fields = config.fields
    val calculations = config.calculations
    val reader = FormReader(fields, phones)
    private val draftKeeper = DraftKeeper(drafts, FormDrafts(reader, phones), diagnostics)

    /** The edited item's ID; `null` for a new item. */
    private val existingId: String? = saved.get<String>(ARG_RECORD_ID)
    val isExisting: Boolean = existingId != null
    private val closeAfterSave: Boolean = isExisting || saved.get<Boolean>(ARG_CLOSE_AFTER_SAVE) == true

    /** The headline field of the item's title (the domain's first list field). */
    val titleField: FieldDefinition? = config.listFields.firstOrNull()?.let { id -> fields.firstOrNull { it.id == id } }

    /** The saved values of the edited item, for its title. */
    private val mutableSavedValues = MutableStateFlow<RecordValues?>(null)
    val savedValues: StateFlow<RecordValues?> = mutableSavedValues.asStateFlow()

    /** The formatting locale; drafts are stored canonically, but typed numbers are read with it. */
    private var locale: Locale = Locale.getDefault()

    private val mutableState = MutableStateFlow(restoredState(saved, reader, existingId))
    val state: StateFlow<CaptureUiState> = mutableState.asStateFlow()

    val appCurrency: StateFlow<Currency?> =
        settings.currency.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val phoneSupport: StateFlow<PhoneSupport> = phoneSupport(phones, settings, background)
        .stateIn(viewModelScope, SharingStarted.Eagerly, PhoneSupport())

    private val eventChannel = Channel<CaptureEvent>(Channel.BUFFERED)
    val events: Flow<CaptureEvent> = eventChannel.receiveAsFlow()

    /** The item's photos and clips; an existing item's changes wait for Save. */
    val attachments = FormAttachments(
        scope = viewModelScope,
        stored = stored,
        limits = AttachmentLimits(config.photoPolicy, config.audioPolicy),
        pictureInput = pictureInput,
        devices = devices,
        saved = saved,
        owner = mutableState.map { AttachmentOwner(it.recordId, it.staging) }.distinctUntilChanged(),
        current = { mutableState.value.let { AttachmentOwner(it.recordId, it.staging) } },
        callbacks = AttachmentCallbacks(
            prepare = {
                // The draft must exist before the first photo or clip, or the orphan sweep could remove them; an
                // existing item's draft names its original photos and clips, so a discard can tell the added ones.
                change { it.copy(dirty = true) }
                draftKeeper.write(mutableState.value, locale) { true }
            },
            stage = { staging -> change { it.copy(staging = staging, dirty = true) } },
            onScanRead = { id, input ->
                onInputChange(id, input)
                onBlur(id)
            }
        ),
        diagnostics = diagnostics
    )

    val deletion = ItemDeletion(
        scope = viewModelScope,
        deleter = deleter,
        diagnostics = diagnostics,
        beforeDelete = { attachments.audio.release() },
        onDone = { deleted ->
            if (deleted) {
                change { it.copy(dirty = false) }
                draftKeeper.delete(mutableState.value.recordId)
            }
            eventChannel.send(if (deleted) CaptureEvent.DELETED else CaptureEvent.DELETE_FAILED)
        }
    )

    private val itemRecords =
        ItemRecords(records, stored, ItemLinks(categoryLinks, contactLinks), draftKeeper, clock)

    /** Every category, for choosing the item's categories. */
    val allCategories: StateFlow<List<Category>> =
        categoryLinks.categories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Every contact, for choosing the item's related contacts. */
    val allContacts: StateFlow<List<Contact>> =
        contactLinks.contacts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            if (existingId == null) {
                // An earlier new item's draft is offered only while the form has no entries of its own.
                val earlier = draftKeeper.newest(exceptRecordId = mutableState.value.recordId)
                    ?.let { ResumableDraft(it.recordId, it.updatedAt) }
                change { state -> if (state.dirty) state else state.copy(resumable = earlier) }
                return@launch
            }
            val opened = try {
                itemRecords.open(existingId, reader, locale, restored = saved.contains(KEY_INPUTS))
            } catch (e: SQLException) {
                diagnostics.report(e, ERROR_LOAD, CONTEXT_SAVE)
                null
            }
            mutableSavedValues.value = opened?.values
            when {
                opened == null -> change { it.copy(loading = false, missing = true) }
                opened.state != null -> change { opened.state }
            }
        }
        viewModelScope.launch { autosave() }
    }

    fun setLocale(locale: Locale) {
        this.locale = locale
    }

    fun onInputChange(id: FieldId, input: FieldInput) =
        change { it.copy(inputs = it.inputs + (id to input), dirty = true) }

    fun onBlur(id: FieldId) = change { it.copy(touched = it.touched + id) }

    /** The item's categories or related contacts changed in their selection list. */
    fun onRelatedChange(categories: Set<String>? = null, contacts: Set<String>? = null) = change {
        it.copy(categories = categories ?: it.categories, contacts = contacts ?: it.contacts, dirty = true)
    }

    /** A contact created from the contacts list is related to the item. */
    fun onContactReturned(id: String) = onRelatedChange(contacts = mutableState.value.contacts + id)

    /** Saves the item when the form is valid; otherwise shows every error. A second tap while saving is ignored. */
    fun save() {
        val current = mutableState.value
        if (current.busy || attachments.jobs.processing.value) return
        attachments.audio.release()
        val reading = reader.read(current.inputs, FormEnvironment(locale, appCurrency.value))
        if (!reading.isValid || !attachments.hasEnough) {
            change { it.copy(saveAttempted = true) }
            return
        }
        change { it.copy(saving = true) }
        viewModelScope.launch {
            // Attachments are added before the record and the draft is deleted after it (claude/main/branches.md,
            // *Databases across branches*); removed ones go once the record is saved.
            val error = try {
                val staging = itemRecords.write(current, reading.values)
                change { it.copy(staging = staging) }
                null
            } catch (e: SQLException) {
                e
            } catch (e: IOException) {
                e
            }
            if (error == null) {
                settings.rememberPhoneRegions(reading.values, phones, diagnostics)
                if (closeAfterSave) {
                    change { it.copy(dirty = false) }
                } else {
                    change { CaptureUiState.fresh(reader) }
                }
                draftKeeper.delete(current.recordId)
                eventChannel.send(if (closeAfterSave) CaptureEvent.SAVED_AND_CLOSED else CaptureEvent.SAVED)
            } else {
                diagnostics.report(error, ERROR_SAVE, CONTEXT_SAVE)
                change { it.copy(saving = false) }
                eventChannel.send(if (error.isStorageFull()) CaptureEvent.STORAGE_FULL else CaptureEvent.SAVE_FAILED)
            }
        }
    }

    /** Throws the entries, the added photos and clips and the draft away (after the user confirmed it). */
    fun discard() {
        attachments.audio.release()
        val current = mutableState.value
        if (current.staging == null) change { CaptureUiState.fresh(reader) } else change { it.copy(dirty = false) }
        viewModelScope.launch { itemRecords.forget(current.recordId, current.staging) }
    }

    /** Continues the offered draft; entries typed meanwhile are replaced. */
    fun resume() {
        val offer = mutableState.value.resumable ?: return
        viewModelScope.launch {
            var read: DraftContent? = null
            val error = diagnostics.attempt(ERROR_LOAD, CONTEXT_SAVE) {
                read = draftKeeper.content(offer.recordId, locale)
            }
            // The draft stays offered when it cannot be read now.
            if (error != null) return@launch
            val content = read
            val previous = mutableState.value
            change {
                previous.copy(
                    inputs = reader.emptyInputs() + content?.inputs.orEmpty(),
                    recordId = offer.recordId,
                    touched = emptySet(),
                    saveAttempted = false,
                    dirty = content != null,
                    resumable = null,
                    staging = content?.staging ?: previous.staging,
                    categories = content?.categories ?: previous.categories,
                    contacts = content?.contacts ?: previous.contacts
                )
            }
            if (previous.recordId != offer.recordId) itemRecords.forget(previous.recordId, staging = null)
        }
    }

    /** Deletes the offered draft without continuing it. */
    fun dismissResumable() {
        val offer = mutableState.value.resumable ?: return
        val staging = mutableState.value.staging
        change { it.copy(resumable = null, staging = staging?.let { MediaStaging(original = it.original) }) }
        viewModelScope.launch { itemRecords.forget(offer.recordId, staging) }
    }

    /** Writes the draft once the entries have not changed for [AUTOSAVE_DELAY_MS]. */
    @OptIn(FlowPreview::class)
    private suspend fun autosave() {
        mutableState
            .debounce(AUTOSAVE_DELAY_MS)
            .filter { it.dirty && !it.saving && deletion.state.value == null }
            .collect { state ->
                // The form may have been saved, discarded or replaced while waiting.
                draftKeeper.write(state, locale) {
                    mutableState.value.let { it.recordId == state.recordId && it.dirty }
                }
            }
    }

    override fun onCleared() = attachments.audio.release()

    private fun change(transform: (CaptureUiState) -> CaptureUiState) {
        mutableState.update(transform)
        val state = mutableState.value
        if (state.loading || state.missing) return
        saved[KEY_INPUTS] = FormInputsCodec.encode(state.inputs)
        saved[KEY_RECORD_ID] = state.recordId
        saved[KEY_TOUCHED] = ArrayList(state.touched.map { it.value })
        saved[KEY_ATTEMPTED] = state.saveAttempted
        saved[KEY_DIRTY] = state.dirty
        state.staging?.saveTo(saved)
        saved[KEY_CATEGORIES] = ArrayList(state.categories)
        saved[KEY_CONTACTS] = ArrayList(state.contacts)
    }

    companion object {
        /** Navigation arguments (`CaptureRoute`): the edited item, and whether a new item's form closes on Save. */
        const val ARG_RECORD_ID = "recordId"
        const val ARG_CLOSE_AFTER_SAVE = "closeAfterSave"

        private const val ERROR_SAVE = "capture.save_failed"
        private const val ERROR_LOAD = "capture.load_failed"
        private const val CONTEXT_SAVE = "capture.save"
        const val KEY_INPUTS = "capture.inputs"
        const val KEY_RECORD_ID = "capture.record_id"
        const val KEY_TOUCHED = "capture.touched"
        const val KEY_ATTEMPTED = "capture.save_attempted"
        const val KEY_DIRTY = "capture.dirty"
        const val KEY_CATEGORIES = "capture.categories"
        const val KEY_CONTACTS = "capture.contacts"
    }
}

/** The form as it was before process death; an existing item that was not read yet starts loading. */
private fun restoredState(saved: SavedStateHandle, reader: FormReader, existingId: String?): CaptureUiState {
    val restored = saved.get<String>(CaptureViewModel.KEY_INPUTS)
    val inputs = restored?.let { FormInputsCodec.decode(it, reader) }.orEmpty()
    return CaptureUiState(
        inputs = reader.emptyInputs() + inputs,
        recordId = existingId ?: saved.get<String>(CaptureViewModel.KEY_RECORD_ID) ?: RecordId.random().value,
        touched = saved.get<ArrayList<String>>(CaptureViewModel.KEY_TOUCHED).orEmpty().map(::FieldId).toSet(),
        saveAttempted = saved.get<Boolean>(CaptureViewModel.KEY_ATTEMPTED) ?: false,
        dirty = saved.get<Boolean>(CaptureViewModel.KEY_DIRTY) ?: false,
        staging = existingId?.let { MediaStaging.restore(saved) ?: MediaStaging() },
        categories = saved.get<ArrayList<String>>(CaptureViewModel.KEY_CATEGORIES).orEmpty().toSet(),
        contacts = saved.get<ArrayList<String>>(CaptureViewModel.KEY_CONTACTS).orEmpty().toSet(),
        loading = existingId != null && restored == null
    )
}
