package com.businessdatamanager.feature.capture

import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.forms.AUTOSAVE_DELAY_MS
import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.media.AttachmentOutcome
import com.businessdatamanager.core.media.CameraPurpose
import com.businessdatamanager.core.media.MediaEvent
import com.businessdatamanager.core.media.scan.ScanDecodeResult
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.ScanFormat
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.testing.FakeAttachments
import com.businessdatamanager.core.testing.FakeAudioDevices
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeDrafts
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.feature.capture.TestDomainConfig.Companion.AMOUNT
import com.businessdatamanager.feature.capture.TestDomainConfig.Companion.PHONE
import com.businessdatamanager.feature.capture.TestDomainConfig.Companion.TITLE
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class CaptureViewModelTest {
    private val store = FakeRecordStore()
    private val settings = FakeSettings()
    private val drafts = FakeDrafts()
    private val diagnostics = FakeDiagnostics()
    private val attachments = FakeAttachments(drafts, OwnerTable.ITEMS)
    private val devices = FakeAudioDevices()
    private val deleter = FakeDeleter(store, attachments, drafts)
    private val categories = FakeCategoryLinks()
    private val contacts = FakeContactLinks()
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val now = Instant.parse("2026-10-06T10:00:00Z")

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle(), config: TestDomainConfig = TestDomainConfig()) =
        CaptureViewModel(
            config,
            store,
            drafts,
            phones,
            settings,
            diagnostics,
            attachments,
            attachments,
            devices,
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

    private fun waitForAutosave() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(AUTOSAVE_DELAY_MS + 100))

    @Test
    fun invalidFormIsNotSavedAndShowsAllErrors() {
        val vm = viewModel()

        vm.save()
        idle()

        assertTrue(vm.state.value.saveAttempted)
        assertEquals(emptyList<Any>(), store.saved)
    }

    @Test
    fun validFormIsSavedWithCanonicalValuesAndStartsFresh() {
        val vm = viewModel()
        val events = mutableListOf<CaptureEvent>()
        val collector = kotlinx.coroutines.MainScope().launch { vm.events.collect { events += it } }
        vm.onInputChange(TITLE, FieldInput.Text("Order"))
        vm.onInputChange(AMOUNT, FieldInput.Number("1.234,5"))
        vm.onInputChange(PHONE, FieldInput.Phone("030 123456"))

        vm.save()
        idle()

        val record = store.saved.single()
        assertEquals(FieldValue.Text.of("Order"), record.values[TITLE])
        assertEquals(FieldValue.Decimal(BigDecimal("1234.50")), record.values[AMOUNT])
        assertEquals(FieldValue.Phone("+4930123456"), record.values[PHONE])
        assertEquals(now, record.createdAt)
        assertEquals(listOf("DE"), runBlocking { settings.recentPhoneRegions.first() })
        assertEquals(listOf(CaptureEvent.SAVED), events)
        assertFalse(vm.state.value.dirty)
        assertEquals(FieldInput.Text(), vm.state.value.inputs[TITLE])
        collector.cancel()
    }

    @Test
    fun aFailedSaveKeepsTheEntries() {
        store.failing = true
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Order"))

        vm.save()
        idle()

        assertFalse(vm.state.value.saving)
        assertEquals(FieldInput.Text("Order"), vm.state.value.inputs[TITLE])
        assertEquals(listOf("capture.save_failed"), diagnostics.codes)
    }

    @Test
    fun aFullStorageIsToldAndKeepsTheEntries() {
        store.isFull = true
        val vm = viewModel()
        val events = mutableListOf<CaptureEvent>()
        val collector = kotlinx.coroutines.MainScope().launch { vm.events.collect { events += it } }
        vm.onInputChange(TITLE, FieldInput.Text("Order"))

        vm.save()
        idle()

        assertEquals(listOf(CaptureEvent.STORAGE_FULL), events)
        assertEquals(FieldInput.Text("Order"), vm.state.value.inputs[TITLE])
        assertEquals(listOf("capture.save_failed"), diagnostics.codes)
        collector.cancel()
    }

    @Test
    fun aSecondSaveWhileSavingIsIgnored() {
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Order"))

        vm.save()
        vm.save()
        idle()

        assertEquals(1, store.saved.size)
    }

    @Test
    fun entriesSurviveProcessDeath() {
        val handle = SavedStateHandle()
        val first = viewModel(handle)
        first.onInputChange(TITLE, FieldInput.Text("Draft"))
        first.onBlur(TITLE)

        val restored = viewModel(handle)

        assertEquals(FieldInput.Text("Draft"), restored.state.value.inputs[TITLE])
        assertEquals(setOf(TITLE), restored.state.value.touched)
        assertTrue(restored.state.value.dirty)
    }

    @Test
    fun discardEmptiesTheForm() {
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Draft"))

        vm.discard()

        assertFalse(vm.state.value.dirty)
        assertEquals(FieldInput.Text(), vm.state.value.inputs[TITLE])
    }

    @Test
    fun entriesAreAutosavedCanonicallyAfterAQuietSecond() {
        val vm = viewModel()
        vm.onInputChange(AMOUNT, FieldInput.Number("1.234,5"))
        vm.onInputChange(PHONE, FieldInput.Phone("030 123456"))
        idle()
        assertTrue(drafts.stored.isEmpty())

        waitForAutosave()

        val json = drafts.stored.getValue(vm.state.value.recordId).valuesJson
        assertTrue(json, json.contains("\"1234.5\""))
        assertTrue(json, json.contains("+4930123456"))
    }

    @Test
    fun savingUsesTheDraftIdAndDeletesTheDraft() {
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Order"))
        waitForAutosave()
        val recordId = vm.state.value.recordId

        vm.save()
        idle()
        waitForAutosave()

        assertEquals(recordId, store.saved.single().id.value)
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun discardDeletesTheDraft() {
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Order"))
        waitForAutosave()

        vm.discard()
        idle()
        waitForAutosave()

        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun aDraftThatCannotBeDeletedIsOnlyRecorded() {
        drafts.failing = true
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Lens"))
        vm.save()
        idle()
        assertFalse(vm.state.value.saving)
        assertFalse(vm.state.value.dirty)
        vm.discard()
        idle()
        assertEquals(listOf("capture.draft_failed", "capture.draft_failed"), diagnostics.codes)
    }

    @Test
    fun anEarlierDraftIsOfferedAndCanBeResumedInAnotherLanguage() {
        val earlier = viewModel()
        earlier.onInputChange(TITLE, FieldInput.Text("Unfinished"))
        earlier.onInputChange(AMOUNT, FieldInput.Number("1,5"))
        waitForAutosave()
        val earlierId = earlier.state.value.recordId

        val vm = viewModel()
        vm.setLocale(Locale.US)
        assertEquals(ResumableDraft(earlierId, drafts.time), vm.state.value.resumable)

        vm.resume()
        idle()

        assertEquals(earlierId, vm.state.value.recordId)
        assertEquals(FieldInput.Text("Unfinished"), vm.state.value.inputs[TITLE])
        assertEquals(FieldInput.Number("1.5"), vm.state.value.inputs[AMOUNT])
        assertEquals(null, vm.state.value.resumable)
    }

    @Test
    fun aDraftThatCannotBeReadNowIsKept() {
        val earlier = viewModel()
        earlier.onInputChange(TITLE, FieldInput.Text("Unfinished"))
        waitForAutosave()
        val vm = viewModel()
        val recordId = vm.state.value.recordId

        drafts.unreadable = true
        vm.resume()
        idle()

        assertEquals(earlier.state.value.recordId, vm.state.value.resumable?.recordId)
        assertEquals(recordId, vm.state.value.recordId)
        assertEquals(1, drafts.stored.size)
        assertEquals(null, viewModel().state.value.resumable)
    }

    @Test
    fun dismissingTheOfferDeletesTheEarlierDraft() {
        val earlier = viewModel()
        earlier.onInputChange(TITLE, FieldInput.Text("Unfinished"))
        waitForAutosave()

        val vm = viewModel()
        vm.dismissResumable()
        idle()

        assertEquals(null, vm.state.value.resumable)
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun noOfferWhileTheFormHasEntries() {
        val earlier = viewModel()
        earlier.onInputChange(TITLE, FieldInput.Text("Unfinished"))
        waitForAutosave()
        val handle = SavedStateHandle()
        viewModel(handle).onInputChange(TITLE, FieldInput.Text("Current"))

        val restored = viewModel(handle)

        assertEquals(null, restored.state.value.resumable)
    }

    @Test
    fun theDraftIsWrittenBeforeTheFirstPhotoIsAdded() {
        val vm = viewModel()

        vm.attachments.addPhotos(listOf(Uri.parse("content://test/photo")))
        idle()

        assertEquals(listOf(true), attachments.draftExistedOnAdd)
        assertEquals(1, vm.attachments.photos.value.size)
        assertTrue(vm.state.value.dirty)
    }

    @Test
    fun discardingDeletesThePhotos() {
        val vm = viewModel()
        vm.attachments.addPhotos(listOf(Uri.parse("content://test/photo")))
        idle()

        vm.discard()
        idle()

        assertTrue(attachments.photos.value.isEmpty())
        assertTrue(drafts.stored.isEmpty())
    }

    @Test
    fun savingNeedsTheMinimumNumberOfPhotos() {
        val vm = viewModel(config = TestDomainConfig(minPhotos = 1))
        vm.onInputChange(TITLE, FieldInput.Text("Order"))

        vm.save()
        idle()
        assertTrue(vm.state.value.saveAttempted)
        assertTrue(store.saved.isEmpty())

        vm.attachments.addPhotos(listOf(Uri.parse("content://test/photo")))
        idle()
        vm.save()
        idle()
        assertEquals(1, store.saved.size)
    }

    @Test
    fun photoLimitIsReported() {
        val vm = viewModel()
        val events = mutableListOf<MediaEvent>()
        val collector = kotlinx.coroutines.MainScope().launch { vm.attachments.events.collect { events += it } }
        attachments.nextOutcome = AttachmentOutcome.LIMIT_REACHED

        vm.attachments.addPhotos(listOf(Uri.parse("content://a"), Uri.parse("content://b")))
        idle()

        assertEquals(listOf(MediaEvent.PHOTO_LIMIT), events)
        collector.cancel()
    }

    @Test
    fun aCodeReadWithTheCameraFillsTheFieldAndTheTempFileIsDeleted() {
        val vm = viewModel()
        attachments.codeResult = ScanDecodeResult.Found(FieldValue.Scan(ScanFormat.EAN_13, "4006381333931"))

        vm.attachments.pictures.cameraTarget(CameraPurpose(scanField = TestDomainConfig.CODE))
        vm.attachments.pictures.onCameraResult(taken = true, fields = vm.fields)
        idle()

        val input = vm.state.value.inputs[TestDomainConfig.CODE] as FieldInput.Scan
        assertEquals(FieldValue.Scan(ScanFormat.EAN_13, "4006381333931"), ScanJson.decode(requireNotNull(input.json)))
        assertEquals(1, attachments.deletedTemps.size)
        assertTrue(attachments.photos.value.isEmpty())
    }

    @Test
    fun aCancelledCameraOnlyDeletesTheTempFile() {
        val vm = viewModel()

        vm.attachments.pictures.cameraTarget(CameraPurpose(scanField = null))
        vm.attachments.pictures.onCameraResult(taken = false, fields = vm.fields)
        idle()

        assertEquals(1, attachments.deletedTemps.size)
        assertTrue(attachments.photos.value.isEmpty())
    }

    @Test
    fun aNewItemIsSavedWithItsCategories() {
        categories.all.value = listOf(com.businessdatamanager.core.data.Category("c1", null, "Tools"))
        val vm = viewModel()
        vm.onInputChange(TITLE, FieldInput.Text("Order"))
        vm.onRelatedChange(categories = setOf("c1"))

        vm.save()
        idle()

        assertEquals(setOf("c1"), categories.links[store.saved.single().id.value])
        assertTrue(vm.state.value.categories.isEmpty())
    }

    @Test
    fun photosCanBeReordered() {
        val vm = viewModel()
        vm.attachments.addPhotos(listOf(Uri.parse("content://a"), Uri.parse("content://b")))
        idle()
        val ids = vm.attachments.photos.value.map { it.id }

        vm.attachments.move(AttachmentKind.PHOTO, ids[1], -1)
        idle()

        assertEquals(ids.reversed(), vm.attachments.photos.value.map { it.id })
    }
}
