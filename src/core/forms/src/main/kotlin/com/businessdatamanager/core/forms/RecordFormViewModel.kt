package com.businessdatamanager.core.forms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.media.AttachmentsOf
import com.businessdatamanager.core.media.AudioDevices
import com.businessdatamanager.core.media.PictureInput
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormDrafts
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.FormInputsCodec
import com.businessdatamanager.core.ui.form.FormReader
import java.io.IOException
import java.util.Currency
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The common services of a [RecordFormViewModel]. */
class RecordFormServices @Inject constructor(
    val phones: PhoneNumbers,
    val settings: SettingsRepository,
    val diagnostics: Diagnostics,
    val drafts: DraftsOf,
    val attachments: AttachmentsOf,
    val pictureInput: PictureInput,
    val devices: AudioDevices
)

/** The fields of a form and the entries a new record starts with. */
class RecordFormFields(val all: List<FieldDefinition>, val initial: Map<FieldId, FieldInput> = emptyMap())

/**
 * Creating, changing and deleting a common record with photos and clips (tasks, locations). It behaves like the item
 * form (`claude/features/capture.md`, *Item form*, *Drafts*): generated fields, photo and clip changes of an existing
 * record that wait for Save, an autosaved draft offered for resuming, and a state that survives process death.
 *
 * @param saved holds the edited record's ID as [ARG_RECORD_ID]; none = a new record
 */
@OptIn(FlowPreview::class)
@Suppress("TooManyFunctions") // One handler per action of the form.
abstract class RecordFormViewModel(
    private val fields: RecordFormFields,
    private val store: RecordFormStore,
    services: RecordFormServices,
    private val saved: SavedStateHandle
) : ViewModel() {
    val phones: PhoneNumbers = services.phones
    val reader = FormReader(fields.all, phones)
    protected val settings: SettingsRepository = services.settings
    protected val diagnostics: Diagnostics = services.diagnostics

    /** The formatting locale: typed numbers are read with it. */
    protected var locale: Locale = Locale.getDefault()
        private set

    private val codec = FormDrafts(reader, phones)
    private val drafts = services.drafts.table(store.table)
    private val stored = services.attachments.table(store.table)
    private val draftLock = Mutex()
    private val existingId: String? = saved.get<String>(ARG_RECORD_ID)

    private val mutableState = MutableStateFlow(restore())
    val state: StateFlow<RecordFormState> = mutableState.asStateFlow()

    /** The saved title of the edited record. */
    private val mutableTitle = MutableStateFlow<String?>(null)
    val savedTitle: StateFlow<String?> = mutableTitle.asStateFlow()

    val currency: StateFlow<Currency?> =
        services.settings.currency.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val foldDiacritics: StateFlow<Boolean> =
        services.settings.diacriticInsensitiveSearch.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val eventChannel = Channel<RecordFormEvent>(Channel.BUFFERED)
    val events: Flow<RecordFormEvent> = eventChannel.receiveAsFlow()

    val attachments = FormAttachments(
        scope = viewModelScope,
        stored = stored,
        limits = services.attachments.limits(store.table),
        pictureInput = services.pictureInput,
        devices = services.devices,
        saved = saved,
        owner = mutableState.map { AttachmentOwner(it.recordId, it.staging) }.distinctUntilChanged(),
        current = { mutableState.value.let { AttachmentOwner(it.recordId, it.staging) } },
        callbacks = AttachmentCallbacks(
            prepare = {
                change { it.copy(dirty = true) }
                writeDraft(mutableState.value) { true }
            },
            stage = { staging -> change { it.copy(staging = staging, dirty = true) } }
        ),
        diagnostics = diagnostics
    )

    init {
        viewModelScope.launch { if (existingId == null) offerNewDraft() else open(existingId) }
        viewModelScope.launch {
            mutableState.debounce(AUTOSAVE_DELAY_MS)
                .filter { it.dirty && !it.busy && it.deletion == null }
                .collect { state ->
                    writeDraft(state) { mutableState.value.let { it.recordId == state.recordId && it.dirty } }
                }
        }
    }

    fun setLocale(value: Locale) {
        locale = value
    }

    fun onInputChange(id: FieldId, input: FieldInput) =
        change { it.copy(inputs = it.inputs + (id to input), dirty = true) }

    fun onBlur(id: FieldId) = change { it.copy(touched = it.touched + id) }

    fun onListChange(name: String, values: Collection<String>) =
        change { it.copy(lists = it.lists + (name to values.toList()), dirty = true) }

    /** The contact form is opened from the selection list [name]; a [single] choice is replaced by the new contact. */
    fun awaitContact(name: String, single: Boolean) {
        saved[KEY_AWAITING] = arrayListOf(name, single.toString())
    }

    /** The contact saved in that form is chosen in the list that asked for it. */
    fun onContactReturned(id: String) {
        val (name, single) = saved.get<ArrayList<String>>(KEY_AWAITING) ?: return
        saved[KEY_AWAITING] = null
        val chosen = if (single.toBoolean()) emptyList() else mutableState.value.list(name)
        onListChange(name, (chosen + id).distinct())
    }

    /** Saves a valid form and closes it; otherwise shows every error. A second tap while saving is ignored. */
    fun save() {
        val current = mutableState.value
        if (current.busy || attachments.jobs.processing.value) return
        attachments.audio.release()
        val reading = reader.read(current.inputs, FormEnvironment(locale, currency.value))
        if (!reading.isValid || !attachments.hasEnough) {
            change { it.copy(saveAttempted = true) }
            return
        }
        change { it.copy(saving = true) }
        viewModelScope.launch {
            val error = attempt(ERROR_SAVE) {
                store.save(current.recordId, current.isNew, reading.values, current.lists)
                current.staging?.let { stored.apply(current.recordId, it) }
            }
            if (error == null) {
                change { it.copy(dirty = false) }
                attempt(ERROR_DRAFT) { deleteDraft(current.recordId) }
            } else {
                change { it.copy(saving = false) }
            }
            eventChannel.send(
                when {
                    error == null -> RecordFormEvent.CLOSE
                    error.isStorageFull() -> RecordFormEvent.STORAGE_FULL
                    else -> RecordFormEvent.SAVE_FAILED
                }
            )
        }
    }

    /** Throws the entries, the added photos and clips and the draft away (after the user confirmed it). */
    fun discard() {
        attachments.audio.release()
        val current = mutableState.value
        change { it.copy(dirty = false) }
        viewModelScope.launch { forget(current.recordId, current.staging) }
    }

    /** Continues ([resume]) or deletes the offered draft. */
    fun onResumable(resume: Boolean) {
        val previous = mutableState.value
        val offer = previous.resumable ?: return
        viewModelScope.launch {
            var read: Content? = null
            // A draft that cannot be read now stays offered; a damaged one is deleted.
            if (resume && attempt(ERROR_DRAFT_READ) { read = draftContent(offer.recordId) } != null) return@launch
            val content = read
            if (content == null) {
                change { it.copy(resumable = null, staging = it.staging?.let { s -> MediaStaging(s.original) }) }
                forget(offer.recordId, previous.staging)
                return@launch
            }
            change {
                it.copy(
                    inputs = reader.emptyInputs() + content.inputs,
                    recordId = offer.recordId,
                    lists = content.lists,
                    touched = emptySet(),
                    saveAttempted = false,
                    dirty = true,
                    resumable = null,
                    staging = it.staging?.let { content.staging }
                )
            }
            if (previous.recordId != offer.recordId) forget(previous.recordId, staging = null)
        }
    }

    /** Opens the delete confirmation with what goes with the record. */
    fun requestDelete() {
        val current = mutableState.value
        if (current.isNew || current.busy || current.deletion != null) return
        viewModelScope.launch {
            var deletion: RecordDeletion? = null
            if (attempt(ERROR_DELETE) { deletion = store.deletion(current.recordId) } == null) {
                change { it.copy(deletion = deletion) }
            } else {
                eventChannel.send(RecordFormEvent.DELETE_FAILED)
            }
        }
    }

    fun cancelDelete() = change { if (it.deleting) it else it.copy(deletion = null) }

    fun confirmDelete() {
        val current = mutableState.value
        if (current.deletion == null || current.deleting) return
        change { it.copy(deleting = true) }
        attachments.audio.release()
        viewModelScope.launch {
            val ok = attempt(ERROR_DELETE) { store.delete(current.recordId) } == null
            change { it.copy(deletion = null, deleting = false, dirty = it.dirty && !ok) }
            eventChannel.send(if (ok) RecordFormEvent.CLOSE else RecordFormEvent.DELETE_FAILED)
        }
    }

    override fun onCleared() = attachments.audio.release()

    /** Offers the newest draft of an earlier new record while the form has no entries of its own. */
    private suspend fun offerNewDraft() {
        attempt(ERROR_DRAFT_READ) {
            val draft = drafts.newest(exceptRecordId = mutableState.value.recordId) ?: return@attempt
            change { if (it.dirty) it else it.copy(resumable = ResumableRecord(draft.recordId, draft.updatedAt)) }
        }
    }

    /** Reads the edited record and, unless restored after process death, its entries and its draft to offer. */
    private suspend fun open(id: String) {
        var opened: OpenedRecord? = null
        val error = attempt(ERROR_LOAD) {
            val record = store.load(id)
            opened = record
            mutableTitle.value = record?.title
            if (record != null && mutableState.value.loading) {
                val storedIds = stored.storedIds(id)
                val draft = drafts.load(id)
                // Photos and clips the draft added stay hidden unless the draft is continued.
                val original = draft?.let { draftContent(id)?.staging?.original } ?: storedIds
                change { state ->
                    state.copy(
                        inputs = reader.emptyInputs() + reader.inputsOf(record.values, locale),
                        lists = record.lists,
                        staging = MediaStaging(original = original, removed = storedIds - original),
                        resumable = draft?.let { ResumableRecord(id, it.updatedAt) },
                        loading = false
                    )
                }
            }
        }
        if (error != null || opened == null) change { it.copy(loading = false, missing = true) }
    }

    private class Content(
        val inputs: Map<FieldId, FieldInput>,
        val lists: Map<String, List<String>>,
        val staging: MediaStaging
    )

    /** The stored draft of [recordId]; `null` when there is none or it cannot be read. */
    private suspend fun draftContent(recordId: String): Content? {
        val draft = drafts.load(recordId) ?: return null
        return try {
            val (form, lists, staging) = RecordFormJson.decode(draft.valuesJson)
            Content(codec.decode(form, locale), lists, MediaStaging.fromLists(staging))
        } catch (e: IllegalArgumentException) {
            diagnostics.report(e, ERROR_DRAFT_READ, CONTEXT)
            null
        }
    }

    /** Writes the draft if [stillCurrent] holds once the lock is taken, so none comes back after it was deleted. */
    private suspend fun writeDraft(state: RecordFormState, stillCurrent: () -> Boolean) = draftLock.withLock {
        if (!stillCurrent()) return@withLock
        attempt(ERROR_DRAFT) {
            val json = RecordFormJson.encode(codec.encode(state.inputs, locale), state.lists, state.staging)
            drafts.save(state.recordId, json, isNew = state.isNew)
        }
    }

    private suspend fun deleteDraft(recordId: String) = draftLock.withLock { drafts.delete(recordId) }

    // The draft first: a crash in between leaves only attachments the orphan sweep removes.
    private suspend fun forget(recordId: String, staging: MediaStaging?) {
        attempt(ERROR_DRAFT) {
            deleteDraft(recordId)
            stored.forget(recordId, staging)
        }
    }

    /** As [Diagnostics.attempt], also for a failed file of a photo or clip. */
    private suspend fun attempt(code: String, block: suspend () -> Unit): Exception? = try {
        diagnostics.attempt(code, CONTEXT, block)
    } catch (e: IOException) {
        diagnostics.report(e, code, CONTEXT)
        e
    }

    private fun restore(): RecordFormState {
        val content = saved.get<String>(KEY_FORM)?.let(RecordFormJson::decode)
        val inputs = content?.let { FormInputsCodec.decode(it.first, reader) } ?: fields.initial
        return RecordFormState(
            inputs = reader.emptyInputs() + inputs,
            recordId = existingId ?: saved.get<String>(KEY_ID) ?: UUID.randomUUID().toString(),
            lists = content?.second.orEmpty(),
            staging = existingId?.let { MediaStaging.fromLists(content?.third.orEmpty()) },
            dirty = saved.get<Boolean>(KEY_DIRTY) ?: false,
            saveAttempted = saved.get<Boolean>(KEY_ATTEMPTED) ?: false,
            loading = existingId != null && content == null
        )
    }

    private fun change(transform: (RecordFormState) -> RecordFormState) {
        mutableState.update(transform)
        val state = mutableState.value
        if (state.loading || state.missing) return
        saved[KEY_FORM] = RecordFormJson.encode(FormInputsCodec.encode(state.inputs), state.lists, state.staging)
        saved[KEY_ID] = state.recordId
        saved[KEY_DIRTY] = state.dirty
        saved[KEY_ATTEMPTED] = state.saveAttempted
    }

    companion object {
        /** Navigation argument: the edited record; `null` = a new one. */
        const val ARG_RECORD_ID = "recordId"

        private const val KEY_FORM = "form.entries"
        private const val KEY_ID = "form.id"
        private const val KEY_DIRTY = "form.dirty"
        private const val KEY_ATTEMPTED = "form.attempted"
        private const val KEY_AWAITING = "form.awaiting_contact"
        private const val ERROR_SAVE = "form.save_failed"
        private const val ERROR_LOAD = "form.load_failed"
        private const val ERROR_DELETE = "form.delete_failed"
        private const val ERROR_DRAFT = "form.draft_failed"
        private const val ERROR_DRAFT_READ = "form.draft_unreadable"
        private const val CONTEXT = "form"
    }
}
