package com.businessdatamanager.feature.contacts.contact

import android.database.SQLException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.CommonLimits
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactDeletionImpact
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.forms.AUTOSAVE_DELAY_MS
import com.businessdatamanager.core.forms.phoneSupport
import com.businessdatamanager.core.forms.rememberPhoneRegions
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.form.DraftEnvelope
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormDrafts
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.FormInputsCodec
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.phone.PhoneSupport
import com.businessdatamanager.feature.contacts.ContactDraft
import com.businessdatamanager.feature.contacts.ContactDrafts
import com.businessdatamanager.feature.contacts.ContactFields
import com.businessdatamanager.feature.contacts.ContactsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the system contacts picker returned: the display name, the picked number as written, the lookup key. */
internal data class PickedContact(val name: String, val phone: String?, val key: String?)

/**
 * The contact form.
 *
 * @property addedMessengers messenger fields the user added that are still empty; filled ones are always shown
 * @property deviceKey the phone contact the contact is (or will be) copied from
 * @property offer a phone contact picked again for this contact, whose name and number the user may take over
 * @property resumable the time of an unsaved draft offered for resuming
 */
internal data class ContactFormState(
    val inputs: Map<FieldId, FieldInput>,
    val contactId: String,
    val isNew: Boolean,
    val touched: Set<FieldId> = emptySet(),
    val saveAttempted: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val groups: Set<String> = emptySet(),
    val addedMessengers: Set<FieldId> = emptySet(),
    val deviceKey: String? = null,
    val offer: PickedContact? = null,
    val resumable: ResumableContactDraft? = null,
    val loading: Boolean = false,
    val missing: Boolean = false,
    val deletion: ContactDeletionImpact? = null,
    val deleting: Boolean = false
)

/** A draft offered for resuming: the contact it belongs to and its last change. */
internal data class ResumableContactDraft(val contactId: String, val updatedAt: Instant)

internal sealed interface ContactFormEvent {
    /** The form closes; [created] is the new contact when a selection list asked for it. */
    data class Close(val created: String? = null) : ContactFormEvent

    data object SaveFailed : ContactFormEvent

    /** Not saved: the device storage is full. */
    data object StorageFull : ContactFormEvent

    data object DeleteFailed : ContactFormEvent

    data object PickFailed : ContactFormEvent

    /** The picked phone contact was already copied to [contactId]; the user may open it with the picked values. */
    data class AlreadyCopied(val contactId: String, val name: String, val picked: PickedContact) : ContactFormEvent
}

/**
 * Creating, changing and deleting a contact (`claude/features/contacts.md`, *Contact form*): the name, the phone number
 * and the messengers as generated form fields, the contact's groups, copying from a phone contact, and drafts like the
 * item form (`claude/features/capture.md`, *Drafts*).
 */
@OptIn(FlowPreview::class)
@HiltViewModel
@Suppress("TooManyFunctions") // One handler per action of the form.
internal class ContactFormViewModel(
    private val store: ContactsStore,
    private val drafts: ContactDrafts,
    val phones: PhoneNumbers,
    private val settings: SettingsRepository,
    private val diagnostics: Diagnostics,
    private val saved: SavedStateHandle,
    background: CoroutineDispatcher
) : ViewModel() {
    @Inject
    constructor(
        store: ContactsStore,
        drafts: ContactDrafts,
        phones: PhoneNumbers,
        settings: SettingsRepository,
        diagnostics: Diagnostics,
        saved: SavedStateHandle
    ) : this(store, drafts, phones, settings, diagnostics, saved, Dispatchers.Default)

    val reader = FormReader(ContactFields.all, phones)
    private val codec = FormDrafts(reader, phones)
    private var locale: Locale = Locale.getDefault()

    private val existingId: String? = saved.get<String>(ARG_CONTACT_ID)

    /** Opened from a selection list: choosing or creating a contact here chooses it there. */
    val returns: Boolean = saved.get<Boolean>(ARG_RETURNS) ?: false

    /** The system contacts picker opens at once, a single time. */
    fun consumeOpenPicker(): Boolean {
        val open = saved.get<Boolean>(ARG_FROM_PHONE) ?: false
        saved[ARG_FROM_PHONE] = false
        return open
    }

    private val mutableState = MutableStateFlow(restore())
    val state: StateFlow<ContactFormState> = mutableState.asStateFlow()

    /** The saved name of the edited contact, for the title. */
    private val mutableSavedName = MutableStateFlow<String?>(null)
    val savedName: StateFlow<String?> = mutableSavedName.asStateFlow()

    val groups: StateFlow<List<Group>> = store.groups().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val phoneSupport: StateFlow<PhoneSupport> = phoneSupport(phones, settings, background)
        .stateIn(viewModelScope, SharingStarted.Eagerly, PhoneSupport())

    private val eventChannel = Channel<ContactFormEvent>(Channel.BUFFERED)
    val events: Flow<ContactFormEvent> = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch { open() }
        viewModelScope.launch {
            mutableState.debounce(AUTOSAVE_DELAY_MS)
                .filter { it.dirty && !it.saving && !it.deleting && !it.loading }
                .collect { writeDraft(it) }
        }
    }

    fun setLocale(value: Locale) {
        locale = value
    }

    fun onInputChange(id: FieldId, input: FieldInput) =
        change { it.copy(inputs = it.inputs + (id to input), dirty = true) }

    fun onBlur(id: FieldId) = change { it.copy(touched = it.touched + id) }

    fun onGroupsChange(ids: Set<String>) = change { it.copy(groups = ids, dirty = true) }

    fun addMessenger(id: FieldId) = change { it.copy(addedMessengers = it.addedMessengers + id) }

    /** Removes the link to the phone contact (*Copy from phone contacts*); the values stay. */
    fun removeLink() = change { it.copy(deviceKey = null, dirty = true) }

    /** The messenger fields the form shows: the filled ones and the added ones. */
    fun shownMessengers(state: ContactFormState) = ContactFields.messengers.filter { field ->
        field.id in state.addedMessengers || state.inputs[field.id] != FormReader.emptyInput(field.type)
    }

    /**
     * A phone contact picked in the system picker: fills the name and number of a new contact, or, when it was
     * already copied to another contact, offers to open that one.
     */
    fun onPicked(picked: PickedContact) {
        viewModelScope.launch {
            val key = picked.key?.takeIf { it.length <= CommonLimits.DEVICE_CONTACT_KEY }
            var found: Contact? = null
            // Saving checks the key again.
            diagnostics.attempt(ERROR_LOAD, CONTEXT) { found = key?.let { store.contactByDeviceKey(it) } }
            val owner = found
            if (owner != null && owner.id != mutableState.value.contactId) {
                eventChannel.send(ContactFormEvent.AlreadyCopied(owner.id, owner.name, picked))
                return@launch
            }
            change {
                it.copy(
                    inputs = it.inputs + mapOf(
                        ContactFields.NAME to FieldInput.Text(picked.name),
                        ContactFields.PHONE to FieldInput.Phone(picked.phone.orEmpty())
                    ),
                    deviceKey = key,
                    dirty = true
                )
            }
        }
    }

    /** Takes over the offered name and/or number of a phone contact picked again; both `false` keeps the contact. */
    fun takeOver(name: Boolean, phone: Boolean) = change { state ->
        val offer = state.offer ?: return@change state
        var inputs = state.inputs
        if (name) inputs = inputs + (ContactFields.NAME to FieldInput.Text(offer.name))
        if (phone && offer.phone != null) inputs = inputs + (ContactFields.PHONE to FieldInput.Phone(offer.phone))
        state.copy(inputs = inputs, offer = null, dirty = state.dirty || name || phone)
    }

    /** Saves a valid form and closes it; otherwise shows every error. A second tap while saving is ignored. */
    fun save() {
        val current = mutableState.value
        if (current.saving || current.loading || current.missing) return
        val reading = reader.read(current.inputs, FormEnvironment(locale, null))
        if (!reading.isValid) {
            change { it.copy(saveAttempted = true) }
            return
        }
        change { it.copy(saving = true) }
        viewModelScope.launch {
            val error = diagnostics.attempt(ERROR_SAVE, CONTEXT) {
                val input = ContactFields.input(reading.values, current.deviceKey)
                store.saveContact(current.contactId, current.isNew, input, current.groups)
            }
            if (error == null) {
                settings.rememberPhoneRegions(reading.values, phones, diagnostics)
                change { it.copy(dirty = false) }
                deleteDraft(current.contactId)
            } else {
                change { it.copy(saving = false) }
            }
            eventChannel.send(
                when {
                    error == null -> ContactFormEvent.Close(current.contactId.takeIf { returns })
                    error.isStorageFull() -> ContactFormEvent.StorageFull
                    else -> ContactFormEvent.SaveFailed
                }
            )
        }
    }

    /** Throws the changes and the draft away (after the user confirmed it). */
    fun discard() {
        val id = mutableState.value.contactId
        change { it.copy(dirty = false) }
        viewModelScope.launch { deleteDraft(id) }
    }

    /** Continues ([resume]) or deletes the offered draft. */
    fun onResumable(resume: Boolean) {
        val offer = mutableState.value.resumable ?: return
        viewModelScope.launch {
            var isContinued = false
            val error = diagnostics.attempt(ERROR_DRAFT, CONTEXT) {
                val draft = if (resume) drafts.draft(offer.contactId) else null
                if (draft != null) {
                    continueDraft(draft)
                    isContinued = true
                }
            }
            // A draft that cannot be read now stays offered; a damaged one is deleted.
            if (isContinued || (error != null && error !is IllegalArgumentException)) return@launch
            change { it.copy(resumable = null) }
            deleteDraft(offer.contactId)
        }
    }

    /** @throws IllegalArgumentException when [draft] is damaged */
    private fun continueDraft(draft: ContactDraft) {
        val (form, lists) = DraftEnvelope.unwrap(draft.valuesJson) ?: (draft.valuesJson to emptyMap())
        val inputs = reader.emptyInputs() + codec.decode(form, locale)
        val messengers = lists[KEY_MESSENGERS].orEmpty().map(::FieldId).toSet()
        change {
            it.copy(
                inputs = inputs,
                contactId = draft.contactId,
                groups = lists[KEY_GROUPS].orEmpty().toSet(),
                addedMessengers = messengers,
                deviceKey = lists[KEY_DEVICE].orEmpty().firstOrNull(),
                dirty = true,
                resumable = null
            )
        }
    }

    /** The contact is saved or its entries are thrown away already, so a failure is only recorded. */
    private suspend fun deleteDraft(contactId: String) {
        diagnostics.attempt(ERROR_DRAFT, CONTEXT) { drafts.deleteDraft(contactId) }
    }

    /** Opens the delete confirmation with what the delete affects. */
    fun requestDelete() {
        val current = mutableState.value
        if (current.isNew || current.deletion != null) return
        viewModelScope.launch {
            val impact = runCatching { store.contactImpact(current.contactId) }.getOrNull()
            if (impact == null) {
                eventChannel.send(ContactFormEvent.DeleteFailed)
            } else {
                change { it.copy(deletion = impact) }
            }
        }
    }

    fun cancelDelete() = change { if (it.deleting) it else it.copy(deletion = null) }

    fun confirmDelete() {
        val current = mutableState.value
        if (current.deletion == null || current.deleting) return
        change { it.copy(deleting = true) }
        viewModelScope.launch {
            val ok = diagnostics.attempt(ERROR_DELETE, CONTEXT) { store.deleteContact(current.contactId) } == null
            change { it.copy(deletion = null, deleting = false, dirty = it.dirty && !ok) }
            eventChannel.send(if (ok) ContactFormEvent.Close() else ContactFormEvent.DeleteFailed)
        }
    }

    /** Reports a phone contact that could not be read. */
    fun onPickFailed() {
        eventChannel.trySend(ContactFormEvent.PickFailed)
    }

    private suspend fun open() {
        val id = existingId
        if (id == null) offerNewDraft() else openContact(id)
    }

    /** Offers the newest draft of an earlier new contact while the form has no entries of its own. */
    private suspend fun offerNewDraft() {
        diagnostics.attempt(ERROR_DRAFT, CONTEXT) {
            val draft = drafts.newestNewDraft(exceptId = mutableState.value.contactId) ?: return@attempt
            change {
                if (it.dirty) it else it.copy(resumable = ResumableContactDraft(draft.contactId, draft.updatedAt))
            }
        }
    }

    /** Reads the edited contact; its entries, unless restored after process death, and its draft to offer. */
    private suspend fun openContact(id: String) {
        var contact: Contact? = null
        val error = diagnostics.attempt(ERROR_LOAD, CONTEXT) {
            val opened = store.contact(id)
            contact = opened
            mutableSavedName.value = opened?.name
            if (opened != null && mutableState.value.loading) {
                val draft = drafts.draft(id)
                val groups = store.groupsOf(id)
                change { state ->
                    state.copy(
                        inputs = reader.emptyInputs() + reader.inputsOf(ContactFields.values(opened), locale),
                        groups = groups,
                        deviceKey = opened.deviceContactKey,
                        offer = picked(),
                        resumable = draft?.let { ResumableContactDraft(id, it.updatedAt) },
                        loading = false
                    )
                }
            }
        }
        if (error != null || contact == null) change { it.copy(loading = false, missing = true) }
    }

    private suspend fun writeDraft(state: ContactFormState) {
        try {
            val lists = mapOf(
                KEY_GROUPS to state.groups.toList(),
                KEY_MESSENGERS to state.addedMessengers.map { it.value },
                KEY_DEVICE to listOfNotNull(state.deviceKey)
            )
            val json = DraftEnvelope.wrap(codec.encode(state.inputs, locale), lists)
            if (mutableState.value.let { it.contactId == state.contactId && it.dirty }) {
                drafts.saveDraft(state.contactId, json, state.isNew)
            }
        } catch (e: SQLException) {
            diagnostics.report(e, ERROR_DRAFT, CONTEXT)
        } catch (e: IllegalArgumentException) {
            diagnostics.report(e, ERROR_DRAFT, CONTEXT)
        }
    }

    /** The phone contact picked again for this contact, from the navigation arguments. */
    private fun picked(): PickedContact? = saved.get<String>(ARG_PICKED_NAME)?.let {
        PickedContact(it, saved.get<String>(ARG_PICKED_PHONE), key = null)
    }

    private fun restore(): ContactFormState {
        val inputs = saved.get<String>(KEY_INPUTS)?.let { FormInputsCodec.decode(it, reader) }
        val given = saved.get<String>(ARG_PICKED_NAME).takeIf {
            existingId == null && inputs == null &&
                !it.isNullOrBlank()
        }
        val id = existingId ?: saved.get<String>(KEY_ID) ?: UUID.randomUUID().toString()
        return ContactFormState(
            inputs = reader.emptyInputs() + inputs.orEmpty() +
                listOfNotNull(given?.let { ContactFields.NAME to FieldInput.Text(it) }),
            contactId = id,
            isNew = existingId == null,
            groups = saved.get<ArrayList<String>>(KEY_GROUPS).orEmpty().toSet(),
            addedMessengers = saved.get<ArrayList<String>>(KEY_MESSENGERS).orEmpty().map(::FieldId).toSet(),
            deviceKey = saved.get<String>(KEY_DEVICE),
            dirty = saved.get<Boolean>(KEY_DIRTY) ?: (given != null),
            saveAttempted = saved.get<Boolean>(KEY_ATTEMPTED) ?: false,
            loading = existingId != null && inputs == null
        )
    }

    private fun change(transform: (ContactFormState) -> ContactFormState) {
        mutableState.update(transform)
        val state = mutableState.value
        if (state.loading || state.missing) return
        saved[KEY_INPUTS] = FormInputsCodec.encode(state.inputs)
        saved[KEY_ID] = state.contactId
        saved[KEY_GROUPS] = ArrayList(state.groups)
        saved[KEY_MESSENGERS] = ArrayList(state.addedMessengers.map { it.value })
        saved[KEY_DEVICE] = state.deviceKey
        saved[KEY_DIRTY] = state.dirty
        saved[KEY_ATTEMPTED] = state.saveAttempted
    }

    companion object {
        /** Navigation arguments (`ContactFormRoute`). */
        const val ARG_CONTACT_ID = "contactId"
        const val ARG_PICKED_NAME = "pickedName"
        const val ARG_PICKED_PHONE = "pickedPhone"
        const val ARG_FROM_PHONE = "fromPhone"
        const val ARG_RETURNS = "returnsContact"

        private const val KEY_INPUTS = "contact.inputs"
        private const val KEY_ID = "contact.id"
        private const val KEY_GROUPS = "groups"
        private const val KEY_MESSENGERS = "messengers"
        private const val KEY_DEVICE = "deviceKey"
        private const val KEY_DIRTY = "contact.dirty"
        private const val KEY_ATTEMPTED = "contact.attempted"
        private const val ERROR_SAVE = "contacts.save_failed"
        private const val ERROR_DELETE = "contacts.delete_failed"
        private const val ERROR_DRAFT = "contacts.draft_failed"
        private const val ERROR_LOAD = "contacts.load_failed"
        private const val CONTEXT = "contacts.form"
    }
}
