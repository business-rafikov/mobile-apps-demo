package com.businessdatamanager.core.forms

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.TaskLimits
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.media.AttachmentLimits
import com.businessdatamanager.core.media.AttachmentsOf
import com.businessdatamanager.core.media.MediaEvent
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.testing.FakeAttachments
import com.businessdatamanager.core.testing.FakeAudioDevices
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeDrafts
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import java.time.Duration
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

/** The form shared by tasks and locations (claude/features/tasks.md, *Task form*). */
@RunWith(RobolectricTestRunner::class)
class RecordFormViewModelTest {
    private val drafts = FakeDrafts()
    private val attachments = FakeAttachments(drafts, OwnerTable.TASKS)
    private val store = FakeFormStore(attachments)
    private val diagnostics = FakeDiagnostics()

    private class TestForm(store: RecordFormStore, services: RecordFormServices, saved: SavedStateHandle) :
        RecordFormViewModel(RecordFormFields(listOf(TITLE_FIELD)), store, services, saved)

    private val audioDevices = FakeAudioDevices()

    private fun form(id: String? = null, saved: SavedStateHandle = SavedStateHandle(mapOf("recordId" to id))) =
        TestForm(
            store,
            RecordFormServices(
                LibPhoneNumbers.create(ApplicationProvider.getApplicationContext()),
                FakeSettings(),
                diagnostics,
                { drafts },
                object : AttachmentsOf {
                    override fun table(table: OwnerTable) = attachments

                    override fun limits(table: OwnerTable) = AttachmentLimits(TaskLimits.PHOTOS, TaskLimits.AUDIO)
                },
                attachments,
                audioDevices
            ),
            saved
        ).also { idle() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun autosave() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(AUTOSAVE_DELAY_MS + 100))

    private fun events(vm: RecordFormViewModel) = mutableListOf<RecordFormEvent>().also { list ->
        MainScope().launch { vm.events.collect { list += it } }
    }

    private fun existing() {
        store.records[ID] =
            OpenedRecord("Old", mapOf(TITLE to FieldValue.Text.of("Old")), mapOf("contacts" to listOf("ann")))
        attachments.storedPhoto(ID, "old")
    }

    @Test
    fun aMissingCameraOrFileAppIsToldInsteadOfCrashing() {
        val attachments = form().attachments
        val seen = mutableListOf<MediaEvent>()
        MainScope().launch { attachments.events.collect { seen += it } }
        var wasReset = false
        attachments.openApp(onMissing = { wasReset = true }) { throw ActivityNotFoundException() }
        idle()
        assertEquals(listOf(MediaEvent.NO_APP), seen)
        assertTrue(wasReset)
    }

    @Test
    fun aNewRecordIsSavedWithItsListsAndCloses() {
        val vm = form()
        val events = events(vm)
        vm.onInputChange(TITLE, FieldInput.Text("New"))
        vm.onListChange("contacts", setOf("ann"))
        autosave()
        assertEquals(1, drafts.stored.size)

        vm.save()
        idle()

        val record = store.records.getValue(vm.state.value.recordId)
        assertEquals(FieldValue.Text.of("New"), record.values[TITLE])
        assertEquals(listOf("ann"), record.lists["contacts"])
        assertEquals(listOf(RecordFormEvent.CLOSE), events)
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun anInvalidFormShowsItsErrorsAndIsNotSaved() {
        val vm = form()
        vm.save()
        idle()
        assertTrue(vm.state.value.saveAttempted)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun aFailedSaveKeepsTheEntries() {
        store.failing = true
        val vm = form()
        val events = events(vm)
        vm.onInputChange(TITLE, FieldInput.Text("New"))
        vm.save()
        idle()
        assertEquals(listOf(RecordFormEvent.SAVE_FAILED), events)
        assertFalse(vm.state.value.saving)
        assertTrue(vm.state.value.dirty)
        assertEquals(listOf("form.save_failed"), diagnostics.codes)
    }

    @Test
    fun aDraftThatCannotBeDeletedStillLetsTheFormClose() {
        drafts.failing = true
        val vm = form()
        val events = events(vm)
        vm.onInputChange(TITLE, FieldInput.Text("New"))
        vm.save()
        idle()
        assertEquals(listOf(RecordFormEvent.CLOSE), events)
        form().discard()
        idle()
        assertEquals(listOf("form.draft_failed", "form.draft_failed"), diagnostics.codes)
    }

    @Test
    fun aFullStorageIsToldAndKeepsTheEntries() {
        store.isFull = true
        val vm = form()
        val events = events(vm)
        vm.onInputChange(TITLE, FieldInput.Text("New"))
        vm.save()
        idle()
        assertEquals(listOf(RecordFormEvent.STORAGE_FULL), events)
        assertTrue(vm.state.value.dirty)
    }

    @Test
    fun withoutSpaceNeitherTheCameraNorARecordingStarts() {
        val media = form().attachments
        val seen = mutableListOf<MediaEvent>()
        MainScope().launch { media.events.collect { seen += it } }
        var opened = 0
        attachments.spaceIsLeft = false
        media.editor.withSpace { opened++ }
        media.audio.startRecording()
        idle()
        assertEquals(listOf(MediaEvent.SPACE_LOW, MediaEvent.SPACE_LOW), seen)
        assertEquals(0, opened)
        assertFalse(audioDevices.recording)

        attachments.spaceIsLeft = true
        media.editor.withSpace { opened++ }
        media.audio.startRecording()
        idle()
        assertEquals(1, opened)
        assertTrue(audioDevices.recording)
    }

    @Test
    fun leavingBeforeTheRecordingStartsCancelsIt() {
        val media = form().attachments
        media.audio.startRecording()
        media.audio.release()
        idle()
        assertFalse(audioDevices.recording)
    }

    @Test
    fun aMissingRecordIsReported() {
        assertTrue(form("gone").state.value.missing)
    }

    @Test
    fun aRemovedPhotoOfAnExistingRecordStaysStoredUntilSave() {
        existing()
        val vm = form(ID)
        assertEquals("Old", vm.savedTitle.value)
        vm.attachments.remove(AttachmentKind.PHOTO, "old")
        idle()
        assertTrue(vm.attachments.photos.value.isEmpty())
        assertEquals(1, attachments.photos.value[ID]?.size)

        vm.save()
        idle()
        assertTrue(attachments.photos.value[ID].orEmpty().isEmpty())
    }

    @Test
    fun discardDeletesOnlyTheAddedPhotos() {
        existing()
        val vm = form(ID)
        vm.attachments.addPhotos(listOf(Uri.parse("content://test/new")))
        idle()
        assertEquals(listOf(true), attachments.draftExistedOnAdd)
        assertEquals(2, attachments.photos.value[ID]?.size)

        vm.discard()
        idle()
        assertEquals(listOf("old"), attachments.photos.value[ID]?.map { it.id })
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun unsavedChangesAreOfferedAndContinuedWithTheirLists() {
        existing()
        val first = form(ID)
        first.onInputChange(TITLE, FieldInput.Text("Changed"))
        first.onListChange("contacts", listOf("bob"))
        autosave()

        val second = form(ID)
        assertNotNull(second.state.value.resumable)
        assertEquals(FieldInput.Text("Old"), second.state.value.inputs[TITLE])

        second.onResumable(resume = true)
        idle()
        assertEquals(FieldInput.Text("Changed"), second.state.value.inputs[TITLE])
        assertEquals(listOf("bob"), second.state.value.list("contacts"))
        assertNull(second.state.value.resumable)
    }

    @Test
    fun aDraftThatCannotBeReadNowIsKept() {
        val first = form()
        first.onInputChange(TITLE, FieldInput.Text("Unfinished"))
        autosave()
        val second = form()

        drafts.unreadable = true
        second.onResumable(resume = true)
        idle()

        assertNotNull(second.state.value.resumable)
        assertEquals(1, drafts.stored.size)
        assertNull(form().state.value.resumable)
        existing()
        assertTrue(form(ID).state.value.missing)
    }

    @Test
    fun entriesSurviveProcessDeath() {
        val saved = SavedStateHandle()
        val vm = form(saved = saved)
        vm.onInputChange(TITLE, FieldInput.Text("Typed"))
        vm.onListChange("contacts", listOf("ann"))

        val restored = form(saved = saved)
        assertEquals(FieldInput.Text("Typed"), restored.state.value.inputs[TITLE])
        assertEquals(listOf("ann"), restored.state.value.list("contacts"))
        assertEquals(vm.state.value.recordId, restored.state.value.recordId)
    }

    @Test
    fun aCreatedContactIsChosenInTheListThatAsked() {
        val vm = form()
        vm.onListChange("contacts", listOf("ann"))
        vm.onListChange("assignee", listOf("ann"))
        vm.awaitContact("contacts", single = false)
        vm.onContactReturned("bob")
        vm.awaitContact("assignee", single = true)
        vm.onContactReturned("eve")
        vm.onContactReturned("nobody asked")
        assertEquals(listOf("ann", "bob"), vm.state.value.list("contacts"))
        assertEquals(listOf("eve"), vm.state.value.list("assignee"))
    }

    @Test
    fun deleteAsksFirstAndCloses() {
        existing()
        val vm = form(ID)
        val events = events(vm)
        vm.requestDelete()
        idle()
        assertEquals(RecordDeletion(photos = 1), vm.state.value.deletion)

        vm.confirmDelete()
        idle()
        assertTrue(store.records.isEmpty())
        assertEquals(listOf(RecordFormEvent.CLOSE), events)
    }

    private companion object {
        const val ID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301"
        val TITLE = FieldId("title")
        val TITLE_FIELD =
            FieldDefinition(TITLE, TextRes(R.string.home_action_new_item), FieldType.TEXT, required = true)
    }
}
