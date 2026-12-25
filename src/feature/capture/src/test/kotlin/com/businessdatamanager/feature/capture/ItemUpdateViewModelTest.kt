package com.businessdatamanager.feature.capture

import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.forms.AUTOSAVE_DELAY_MS
import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.testing.FakeAttachments
import com.businessdatamanager.core.testing.FakeAudioDevices
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeDrafts
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.feature.capture.TestDomainConfig.Companion.TITLE
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The update form of an existing item and the Add new form of the list (claude/features/capture.md, *Item form*). */
@RunWith(RobolectricTestRunner::class)
class ItemUpdateViewModelTest {
    private val store = FakeRecordStore()
    private val settings = FakeSettings()
    private val drafts = FakeDrafts()
    private val diagnostics = FakeDiagnostics()
    private val attachments = FakeAttachments(drafts, OwnerTable.ITEMS)
    private val deleter = FakeDeleter(store, attachments, drafts)
    private val categories = FakeCategoryLinks()
    private val contacts = FakeContactLinks()
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val created = Instant.parse("2026-10-01T09:00:00Z")
    private val now = Instant.parse("2026-10-06T10:00:00Z")
    private val id = RecordId.random()

    private fun existing(title: String = "Order") {
        store.saved += Record(id, mapOf(TITLE to FieldValue.Text.of(title)), created, created)
    }

    private fun viewModel(
        saved: SavedStateHandle = SavedStateHandle(mapOf(CaptureViewModel.ARG_RECORD_ID to id.value))
    ) = CaptureViewModel(
        TestDomainConfig(),
        store,
        drafts,
        phones,
        settings,
        diagnostics,
        attachments,
        attachments,
        FakeAudioDevices(),
        deleter,
        categories,
        contacts,
        saved,
        Clock.fixed(now, ZoneOffset.UTC),
        Dispatchers.Unconfined
    ).also {
        it.setLocale(Locale.GERMANY)
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun events(vm: CaptureViewModel): MutableList<CaptureEvent> = mutableListOf<CaptureEvent>().also { list ->
        MainScope().launch { vm.events.collect { list += it } }
    }

    @Test
    fun opensTheItemWithItsValues() {
        existing()

        val vm = viewModel()

        assertFalse(vm.state.value.loading)
        assertEquals(FieldInput.Text("Order"), vm.state.value.inputs[TITLE])
        assertEquals(id.value, vm.state.value.recordId)
        assertFalse(vm.state.value.dirty)
        assertNotNull(vm.savedValues.value)
    }

    @Test
    fun aMissingItemIsReported() {
        val vm = viewModel()

        assertTrue(vm.state.value.missing)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun savingAnEditKeepsTheCreationTimeAndCloses() {
        existing()
        val vm = viewModel()
        val events = events(vm)
        vm.onInputChange(TITLE, FieldInput.Text("Changed"))

        vm.save()
        idle()

        val record = store.saved.single()
        assertEquals(FieldValue.Text.of("Changed"), record.values[TITLE])
        assertEquals(created, record.createdAt)
        assertEquals(now, record.updatedAt)
        assertEquals(listOf(CaptureEvent.SAVED_AND_CLOSED), events)
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun aRemovedPhotoStaysStoredUntilSave() {
        existing()
        attachments.storedPhoto(id.value, "old")
        val vm = viewModel()

        vm.attachments.remove(AttachmentKind.PHOTO, "old")
        idle()
        assertTrue(vm.attachments.photos.value.isEmpty())
        assertEquals(1, attachments.photos.value[id.value]?.size)

        vm.save()
        idle()
        assertTrue(attachments.photos.value[id.value].orEmpty().isEmpty())
    }

    @Test
    fun aNewOrderIsAppliedOnSave() {
        existing()
        attachments.storedPhoto(id.value, "first")
        attachments.storedPhoto(id.value, "second")
        val vm = viewModel()

        vm.attachments.move(AttachmentKind.PHOTO, "second", -1)
        idle()
        assertEquals(listOf("second", "first"), vm.attachments.photos.value.map { it.id })
        assertEquals(listOf("first", "second"), attachments.photos.value[id.value]?.map { it.id })

        vm.save()
        idle()
        assertEquals(listOf("second", "first"), attachments.photos.value[id.value]?.map { it.id })
    }

    @Test
    fun discardDeletesOnlyTheAddedPhotosAndTheDraft() {
        existing()
        attachments.storedPhoto(id.value, "old")
        val vm = viewModel()
        vm.attachments.remove(AttachmentKind.PHOTO, "old")
        vm.attachments.addPhotos(listOf(Uri.parse("content://test/new")))
        idle()
        assertTrue(drafts.stored.containsKey(id.value))

        vm.discard()
        idle()

        assertEquals(listOf("old"), attachments.photos.value[id.value]?.map { it.id })
        assertTrue(drafts.stored.isEmpty())
        assertEquals(FieldValue.Text.of("Order"), store.saved.single().values[TITLE])
    }

    @Test
    fun unsavedChangesAreOfferedAgainAndCanBeContinued() {
        existing()
        attachments.storedPhoto(id.value, "old")
        val first = viewModel()
        first.onInputChange(TITLE, FieldInput.Text("Changed"))
        first.attachments.remove(AttachmentKind.PHOTO, "old")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(AUTOSAVE_DELAY_MS + 100))
        assertFalse(drafts.stored.getValue(id.value).isNew)

        val second = viewModel()
        assertNotNull(second.state.value.resumable)
        assertEquals(FieldInput.Text("Order"), second.state.value.inputs[TITLE])
        assertEquals(1, second.attachments.photos.value.size)

        second.resume()
        idle()
        assertEquals(FieldInput.Text("Changed"), second.state.value.inputs[TITLE])
        assertTrue(second.attachments.photos.value.isEmpty())
        assertNull(second.state.value.resumable)
    }

    @Test
    fun dismissingTheOfferDeletesWhatTheDraftAdded() {
        existing()
        val first = viewModel()
        first.attachments.addPhotos(listOf(Uri.parse("content://test/new")))
        idle()

        val second = viewModel()
        assertTrue(second.attachments.photos.value.isEmpty())
        second.dismissResumable()
        idle()

        assertTrue(attachments.photos.value[id.value].orEmpty().isEmpty())
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun deleteAsksWithTheCountsThenDeletesAndCloses() {
        existing()
        attachments.storedPhoto(id.value, "old")
        val vm = viewModel()
        val events = events(vm)

        vm.deletion.request(id.value)
        idle()
        assertEquals(DeletionState(photos = 1, clips = 0), vm.deletion.state.value)

        vm.deletion.confirm(id.value)
        idle()
        assertTrue(store.saved.isEmpty())
        assertTrue(attachments.photos.value[id.value].orEmpty().isEmpty())
        assertEquals(listOf(CaptureEvent.DELETED), events)
        assertNull(vm.deletion.state.value)
    }

    @Test
    fun aFailedDeleteKeepsTheItem() {
        existing()
        deleter.failing = true
        val vm = viewModel()
        val events = events(vm)

        vm.deletion.request(id.value)
        idle()
        vm.deletion.confirm(id.value)
        idle()

        assertEquals(1, store.saved.size)
        assertEquals(listOf(CaptureEvent.DELETE_FAILED), events)
        assertEquals(listOf("records.delete_failed"), diagnostics.codes)
    }

    @Test
    fun aNewItemFromTheListClosesAfterSave() {
        val vm = viewModel(SavedStateHandle(mapOf(CaptureViewModel.ARG_CLOSE_AFTER_SAVE to true)))
        val events = events(vm)
        vm.onInputChange(TITLE, FieldInput.Text("Order"))

        vm.save()
        idle()

        assertEquals(1, store.saved.size)
        assertEquals(listOf(CaptureEvent.SAVED_AND_CLOSED), events)
    }

    @Test
    fun theItemsCategoriesAreShownAndSaved() {
        existing()
        categories.all.value = listOf(Category("c1", null, "Tools"), Category("c2", null, "Food"))
        categories.links[id.value] = setOf("c1")
        val vm = viewModel()
        assertEquals(setOf("c1"), vm.state.value.categories)

        vm.onRelatedChange(categories = setOf("c2"))
        vm.save()
        idle()

        assertEquals(setOf("c2"), categories.links[id.value])
    }

    @Test
    fun theItemsRelatedContactsAreShownAndSaved() {
        existing()
        val ann = com.businessdatamanager.core.data.Contact("ann", "Ann", null, emptyMap(), created, created)
        contacts.all.value = listOf(ann)
        val vm = viewModel()

        vm.onRelatedChange(contacts = setOf("ann"))
        vm.save()
        idle()

        assertEquals(setOf("ann"), contacts.links[id.value])
        assertEquals(setOf("ann"), viewModel().state.value.contacts)
    }

    @Test
    fun aCategoryDeletedMeanwhileIsLeftOut() {
        existing()
        categories.all.value = listOf(Category("c1", null, "Tools"))
        val vm = viewModel()
        vm.onRelatedChange(categories = setOf("c1", "gone"))

        vm.save()
        idle()

        assertEquals(setOf("c1"), categories.links[id.value])
    }

    @Test
    fun theCategoriesAreKeptInTheDraft() {
        existing()
        categories.all.value = listOf(Category("c1", null, "Tools"))
        viewModel().onRelatedChange(categories = setOf("c1"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(AUTOSAVE_DELAY_MS + 100))

        val second = viewModel()
        assertTrue(second.state.value.categories.isEmpty())
        second.resume()
        idle()

        assertEquals(setOf("c1"), second.state.value.categories)
    }

    @Test
    fun theStagingSurvivesProcessDeath() {
        existing()
        attachments.storedPhoto(id.value, "old")
        val saved = SavedStateHandle(mapOf(CaptureViewModel.ARG_RECORD_ID to id.value))
        viewModel(saved).attachments.remove(AttachmentKind.PHOTO, "old")
        idle()

        val restored = viewModel(saved)

        assertTrue(restored.attachments.photos.value.isEmpty())
        assertTrue(restored.state.value.dirty)
    }
}
