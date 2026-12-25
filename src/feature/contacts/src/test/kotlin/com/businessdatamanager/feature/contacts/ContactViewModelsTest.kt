package com.businessdatamanager.feature.contacts

import android.os.Looper
import androidx.compose.runtime.saveable.SaverScope
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.forms.AUTOSAVE_DELAY_MS
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerService
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeExports
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.feature.contacts.contact.ContactFormEvent
import com.businessdatamanager.feature.contacts.contact.ContactFormViewModel
import com.businessdatamanager.feature.contacts.contact.ContactListViewModel
import com.businessdatamanager.feature.contacts.contact.ContactRow
import com.businessdatamanager.feature.contacts.contact.PickedContact
import com.businessdatamanager.feature.contacts.group.GroupFormEvent
import com.businessdatamanager.feature.contacts.group.GroupFormViewModel
import com.businessdatamanager.feature.contacts.group.GroupListViewModel
import com.businessdatamanager.feature.contacts.navigation.COPIED_SAVER
import java.time.Duration
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The Contacts and Groups sections (claude/features/contacts.md); names and numbers are invented. */
@RunWith(RobolectricTestRunner::class)
class ContactViewModelsTest {
    private val store = FakeContactsStore()
    private val exports = FakeExports()
    private val export = ContactExport(exports, store)
    private val settings = FakeSettings()
    private val diagnostics = FakeDiagnostics()
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val ann = Contact("ann", "Anna Petrova", "+79063293556", emptyMap(), NOW, NOW, deviceContactKey = "key-1")
    private val bob = Contact("bob", "Bob", null, emptyMap(), NOW, NOW)
    private val sellers = Group("g-s", "Sellers", GroupType.SELLERS)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun form(id: String? = null, saved: SavedStateHandle = handle(id)) =
        ContactFormViewModel(store, store, phones, settings, diagnostics, saved, Dispatchers.Unconfined).also {
            it.setLocale(Locale("ru", "RU"))
            idle()
        }

    private fun handle(id: String?) =
        SavedStateHandle(id?.let { mapOf(ContactFormViewModel.ARG_CONTACT_ID to it) }.orEmpty())

    private fun events(vm: ContactFormViewModel) = mutableListOf<ContactFormEvent>().also { list ->
        MainScope().launch { vm.events.collect { list += it } }
    }

    @Test
    fun theExportsNameGroupsAndMembersButNotThePhoneContact() = runBlocking {
        val id = "00000000-0000-0000-0000-000000000001"
        val group = Group("00000000-0000-0000-0000-000000000002", "Sellers", GroupType.SELLERS)
        val contact = ann.copy(id = id, deviceContactKey = "sample-key")
        store.contactList.value = listOf(contact, bob)
        store.membershipMap.value = mapOf(id to setOf(group.id))

        export.contacts(1, 2, listOf(ContactRow(contact, listOf("Sellers"))))
        val row = exports.rows().single()
        assertEquals(ExportCell.Text(ann.name), row["name"])
        assertEquals(ExportCell.Text("Sellers"), row["groups"])
        assertFalse(row.values.any { "sample-key" in it.toString() || id in it.toString() })

        export.groups(2, 1, listOf(group))
        val groupRow = exports.rows().single()
        assertEquals(setOf("name", "type", "contacts"), groupRow.keys)
        assertEquals(ExportCell.Text(ann.name), groupRow["contacts"])
        assertEquals("sellers", (groupRow["type"] as ExportCell.Choice).key)
    }

    @Test
    fun aDraftThatCannotBeDeletedStillLetsTheFormClose() {
        store.contactList.value = listOf(bob)
        store.failingDrafts = true
        val vm = form("bob")
        val events = events(vm)
        vm.save()
        idle()
        assertEquals(1, events.size)
        assertTrue(events.single() is ContactFormEvent.Close)
        form("bob").discard()
        idle()
        assertEquals(listOf("contacts.draft_failed", "contacts.draft_failed"), diagnostics.codes)
    }

    @Test
    fun theQuestionAboutACopiedContactSurvivesProcessDeath() {
        val event = ContactFormEvent.AlreadyCopied("ann", "Anna Petrova", PickedContact("Anna P.", null, "key-1"))
        val saved = with(COPIED_SAVER) { SaverScope { true }.save(event) }
        assertEquals(event, COPIED_SAVER.restore(checkNotNull(saved)))
    }

    @Test
    fun theListIsSortedAndFiltersByNameOrPhone() {
        store.contactList.value = listOf(bob, ann)
        store.groupList.value = listOf(sellers)
        store.membershipMap.value = mapOf("ann" to setOf("g-s"))
        val vm = ContactListViewModel(store, settings, phones, export, SavedStateHandle(), Dispatchers.Unconfined)
        vm.setLocale(Locale("ru", "RU"))
        MainScope().launch { vm.state.collect {} }
        idle()
        assertEquals(listOf("Anna Petrova", "Bob"), vm.state.value.rows?.map { it.contact.name })
        assertEquals(listOf("Sellers"), vm.state.value.rows?.first()?.groupNames)

        vm.onFilterChange("8906")
        idle()
        assertEquals(listOf("Anna Petrova"), vm.state.value.rows?.map { it.contact.name })
    }

    @Test
    fun aNewContactIsSavedWithItsGroupsAndNormalizedPhone() {
        val vm = form()
        val events = events(vm)
        vm.onInputChange(ContactFields.NAME, FieldInput.Text("Ivan"))
        vm.onInputChange(ContactFields.PHONE, FieldInput.Phone("8 906 329-35-56"))
        vm.onGroupsChange(setOf("g-s"))

        vm.save()
        idle()

        val saved = store.contactList.value.single()
        assertEquals("+79063293556", saved.phone)
        assertEquals(setOf("g-s"), store.membershipMap.value[saved.id])
        assertEquals(listOf<ContactFormEvent>(ContactFormEvent.Close()), events)
        assertEquals(listOf("RU"), settings.recentPhoneRegions.value)
    }

    @Test
    fun aContactCreatedFromASelectionListStartsWithTheSearchTextAndIsHandedBack() {
        val vm = form(saved = SavedStateHandle(mapOf("pickedName" to "Ivan", "returnsContact" to true)))
        val events = events(vm)
        assertEquals(FieldInput.Text("Ivan"), vm.state.value.inputs[ContactFields.NAME])

        vm.save()
        idle()

        assertEquals(listOf<ContactFormEvent>(ContactFormEvent.Close(store.contactList.value.single().id)), events)
    }

    @Test
    fun thePhoneContactPickerOpensOnlyOnce() {
        val vm = form(saved = SavedStateHandle(mapOf("fromPhone" to true)))
        assertTrue(vm.consumeOpenPicker())
        assertFalse(vm.consumeOpenPicker())
    }

    @Test
    fun aContactWithoutNameIsNotSaved() {
        val vm = form()
        vm.save()
        idle()
        assertTrue(vm.state.value.saveAttempted)
        assertTrue(store.contactList.value.isEmpty())
    }

    @Test
    fun onlyFilledOrAddedMessengersAreShown() {
        store.contactList.value = listOf(ann)
        val vm = form("ann")
        assertTrue(vm.shownMessengers(vm.state.value).isEmpty())

        vm.addMessenger(ContactFields.messengers.first().id)

        assertEquals(listOf(ContactFields.messengers.first()), vm.shownMessengers(vm.state.value))
    }

    @Test
    fun aPickedPhoneContactFillsTheNewForm() {
        val vm = form()
        vm.onPicked(PickedContact("Ivan Sidorov", "8 906 111-22-33", "key-9"))
        idle()

        assertEquals(FieldInput.Text("Ivan Sidorov"), vm.state.value.inputs[ContactFields.NAME])
        assertEquals("key-9", vm.state.value.deviceKey)
    }

    @Test
    fun aPhoneContactCopiedBeforeOffersTheExistingContact() {
        store.contactList.value = listOf(ann)
        val vm = form()
        val events = events(vm)

        vm.onPicked(PickedContact("Anna P.", "+79060000000", "key-1"))
        idle()

        val event = events.single() as ContactFormEvent.AlreadyCopied
        assertEquals("ann", event.contactId)
        assertEquals(FieldInput.Text(), vm.state.value.inputs[ContactFields.NAME])
    }

    @Test
    fun anExistingContactOffersTheNewlyPickedNameAndNumber() {
        store.contactList.value = listOf(ann)
        val saved = SavedStateHandle(
            mapOf(
                ContactFormViewModel.ARG_CONTACT_ID to "ann",
                ContactFormViewModel.ARG_PICKED_NAME to "Anna P.",
                ContactFormViewModel.ARG_PICKED_PHONE to "+79060000000"
            )
        )
        val vm = form(saved = saved)
        assertNotNull(vm.state.value.offer)

        vm.takeOver(name = true, phone = false)

        assertEquals(FieldInput.Text("Anna P."), vm.state.value.inputs[ContactFields.NAME])
        assertNull(vm.state.value.offer)
        assertTrue(vm.state.value.dirty)
    }

    @Test
    fun theDraftOfAnExistingContactIsOfferedAndContinued() {
        store.contactList.value = listOf(ann)
        val first = form("ann")
        first.onInputChange(ContactFields.NAME, FieldInput.Text("Anna Changed"))
        first.onGroupsChange(setOf("g-s"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(AUTOSAVE_DELAY_MS + 100))
        assertFalse(store.drafts.getValue("ann").isNew)

        val second = form("ann")
        assertNotNull(second.state.value.resumable)
        second.onResumable(true)
        idle()

        assertEquals(FieldInput.Text("Anna Changed"), second.state.value.inputs[ContactFields.NAME])
        assertEquals(setOf("g-s"), second.state.value.groups)
    }

    @Test
    fun aDraftThatCannotBeReadNowIsKeptAndADamagedOneIsDeleted() {
        val first = form()
        first.onInputChange(ContactFields.NAME, FieldInput.Text("Unfinished"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(AUTOSAVE_DELAY_MS + 100))
        val second = form()

        store.unreadableDrafts = true
        second.onResumable(true)
        idle()
        assertNotNull(second.state.value.resumable)
        assertEquals(1, store.drafts.size)
        assertNull(form().state.value.resumable)

        store.unreadableDrafts = false
        store.drafts.entries.forEach { it.setValue(it.value.copy(valuesJson = "{\"form\":")) }
        second.onResumable(true)
        idle()
        assertNull(second.state.value.resumable)
        assertTrue(store.drafts.isEmpty())
    }

    @Test
    fun deleteWarnsWithAssignedTasks() {
        store.contactList.value = listOf(ann)
        store.assignedTasks = 2
        val vm = form("ann")
        vm.requestDelete()
        idle()
        assertTrue(vm.state.value.deletion?.inUse == true)

        vm.confirmDelete()
        idle()
        assertTrue(store.contactList.value.isEmpty())
    }

    @Test
    fun groupsAreListedAndSaved() {
        store.groupList.value = listOf(sellers)
        store.membershipMap.value = mapOf("ann" to setOf("g-s"), "bob" to setOf("g-s"))
        val list = GroupListViewModel(store, settings, export, SavedStateHandle())
        MainScope().launch { list.state.collect {} }
        idle()
        assertEquals(2, list.state.value.rows?.single()?.members)

        val vm = GroupFormViewModel(store, diagnostics, SavedStateHandle()).also { idle() }
        val events = mutableListOf<GroupFormEvent>().also { e -> MainScope().launch { vm.events.collect { e += it } } }
        assertEquals(GroupType.OTHERS, vm.state.value.type)
        vm.onNameChange("Night shift")
        vm.onTypeChange(GroupType.WORKERS)
        vm.save()
        idle()

        assertEquals(GroupType.WORKERS, store.groupList.value.last().type)
        assertEquals(listOf(GroupFormEvent.CLOSE), events)
    }

    @Test
    fun theCountryOfAMessengerNumberIsRemembered() {
        val vm = form()
        val whatsApp = ContactFields.messengerId(MessengerService.WHATSAPP)
        vm.onInputChange(ContactFields.NAME, FieldInput.Text("Linh"))
        vm.onInputChange(ContactFields.PHONE, FieldInput.Phone("8 906 329-35-56"))
        vm.onInputChange(whatsApp, FieldInput.Messenger("+84 912 345 678", kind = ContactKind.PHONE.name))

        vm.save()
        idle()

        assertEquals(setOf("RU", "VN"), settings.recentPhoneRegions.value.toSet())
    }

    @Test
    fun theGroupFormIsRestoredWithItsNameError() {
        val saved = SavedStateHandle()
        val vm = GroupFormViewModel(store, diagnostics, saved).also { idle() }
        vm.onNameChange(" ")
        vm.onNameBlur()

        val restored = GroupFormViewModel(store, diagnostics, saved).also { idle() }

        assertTrue(restored.state.value.showNameError)
        assertTrue(restored.state.value.nameInvalid)
        assertTrue(restored.state.value.dirty)
    }

    @Test
    fun deletingAGroupWarnsWithItsMembers() {
        store.groupList.value = listOf(sellers)
        store.membershipMap.value = mapOf("ann" to setOf("g-s"))
        val vm = GroupFormViewModel(
            store,
            diagnostics,
            SavedStateHandle(mapOf(GroupFormViewModel.ARG_GROUP_ID to "g-s"))
        ).also { idle() }

        vm.requestDelete()
        assertEquals(1, vm.state.value.deletion)
        vm.confirmDelete()
        idle()

        assertTrue(store.groupList.value.isEmpty())
    }
}
