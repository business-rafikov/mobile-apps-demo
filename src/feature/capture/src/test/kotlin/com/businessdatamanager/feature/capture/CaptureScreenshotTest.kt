package com.businessdatamanager.feature.capture

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.Owner
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.PhotoMimeType
import com.businessdatamanager.core.data.StoredAudioClip
import com.businessdatamanager.core.data.StoredPhoto
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.FormMediaState
import com.businessdatamanager.core.forms.MediaStaging
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.media.AudioState
import com.businessdatamanager.core.media.MediaActions
import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.ScanFormat
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.display.FieldValueText
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.core.ui.phone.PhoneSupport
import com.businessdatamanager.core.ui.section.SectionNavigation
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.util.Currency
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Capture form with one field of each control kind, in light and dark, RTL, at the largest font scale and with
 * errors shown (claude/dev/testing.md). Labels reuse common strings; the sample values are generated.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h2600dp-xhdpi")
class CaptureScreenshotTest {
    private val capture = ScreenCapture("capture_")

    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val reader = FormReader(FIELDS, phones)

    @Test
    fun empty() = capture("empty") { Screen(reader.emptyInputs()) }

    @Test
    fun filled() = capture("filled") { Screen(FILLED, media = WITH_MEDIA) }

    @Test
    fun filledDark() = capture("filled_dark", night = true) { Screen(FILLED, media = WITH_MEDIA) }

    @Test
    fun filledRtl() = capture("filled_rtl", rtl = true) { Screen(FILLED, media = WITH_MEDIA) }

    @Test
    fun filledLargestFont() = capture("filled_font_2x", fontScale = 2f) { Screen(FILLED, media = WITH_MEDIA) }

    @Test
    fun filledLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("filled_$tag", rtl = tag == "ar") { Screen(FILLED, media = WITH_MEDIA) }
    }

    @Test
    fun calculated() = capture("calculated") { Screen(FILLED, calculations = CALCULATIONS) }

    @Test
    fun recording() = capture("recording") {
        Screen(FILLED, media = WITH_MEDIA.copy(audio = AudioState(recording = true)))
    }

    @Test
    fun errors() = capture("errors") {
        Screen(reader.emptyInputs() + INVALID, saveAttempted = true)
    }

    @Test
    fun resumeOffer() = capture("resume") {
        Screen(
            reader.emptyInputs(),
            resumable = ResumableDraft(RecordId.random().value, Instant.parse("2026-10-05T08:00:00Z"))
        )
    }

    @Test
    fun existing() = capture("existing") { Screen(FILLED, media = WITH_MEDIA, existing = true) }

    @Test
    fun existingResumeOffer() = capture("existing_resume") {
        Screen(
            FILLED,
            resumable = ResumableDraft(RecordId.random().value, Instant.parse("2026-10-05T08:30:00Z")),
            existing = true
        )
    }

    @Test
    fun deleteDialog() = capture("delete_dialog") {
        DeleteItemDialog(DeletionState(photos = 2, clips = 1), onConfirm = {}, onDismiss = {})
    }

    @Composable
    private fun Screen(
        inputs: Map<FieldId, FieldInput>,
        saveAttempted: Boolean = false,
        resumable: ResumableDraft? = null,
        media: FormMediaState = EMPTY_MEDIA,
        existing: Boolean = false,
        calculations: List<Calculation> = emptyList()
    ) = CaptureScreen(
        title = stringResource(R.string.home_action_new_item),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        fields = FIELDS,
        calculations = { values ->
            val environment = FormEnvironment(formattingLocale(), Currency.getInstance("EUR"))
            CalculationResults(
                calculations,
                values,
                FieldValueText(LocalResources.current, phones, environment, ZoneOffset.UTC)
            )
        },
        reader = reader,
        state = CaptureUiState(
            inputs = reader.emptyInputs() + inputs,
            saveAttempted = saveAttempted,
            resumable = resumable,
            staging = if (existing) MediaStaging() else null,
            categories = if (existing) setOf("saws") else emptySet(),
            contacts = if (existing) setOf("ann") else emptySet()
        ),
        currency = Currency.getInstance("EUR"),
        phoneSupport = PhoneSupport(),
        snackbar = SnackbarHostState(),
        onInputChange = { _, _ -> },
        onBlur = {},
        onSave = {},
        onResume = {},
        onDismissResumable = {},
        onDiscard = {},
        media = FormMedia(media, NO_ACTIONS) { null },
        onReadScan = {},
        onDelete = if (existing) ({}) else null,
        related = RelatedChoices(
            categories = RelatedChoice(
                label = stringResource(R.string.home_section_categories),
                entries = listOf(
                    SelectionEntry("tools", "Tools") { true },
                    SelectionEntry("saws", "Tools / Saws") { true }
                ),
                noneText = R.string.categories_item_none,
                chooseText = R.string.categories_item_choose
            ),
            contacts = RelatedChoice(
                label = stringResource(R.string.home_section_contacts),
                entries = listOf(SelectionEntry("ann", "Ann Example") { true }),
                noneText = R.string.contacts_item_none,
                chooseText = R.string.contacts_item_choose
            )
        ),
        onRelatedChange = { _, _ -> },
        createContact = { _, _ -> }
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val TEXT = FieldId("text")
        val NOTES = FieldId("notes")
        val AMOUNT = FieldId("amount")
        val PRICE = FieldId("price")
        val RATE = FieldId("rate")
        val DATE = FieldId("date")
        val CHOICE = FieldId("choice")
        val TAGS = FieldId("tags")
        val FLAG = FieldId("flag")
        val PHONE = FieldId("phone")
        val EMAIL = FieldId("email")
        val TELEGRAM = FieldId("telegram")
        val SLACK = FieldId("slack")
        val BARCODE = FieldId("barcode")
        val PHOTOS = FieldId("photos")
        val VOICE = FieldId("voice")

        fun field(id: FieldId, label: Int, type: FieldType) =
            FieldDefinition(id = id, label = TextRes(label), type = type)

        val OPTIONS = listOf(
            ChoiceOption("yes", TextRes(R.string.form_boolean_yes)),
            ChoiceOption("no", TextRes(R.string.form_boolean_no))
        )

        val FIELDS = listOf(
            field(TEXT, R.string.home_action_new_item, FieldType.TEXT).copy(required = true),
            field(NOTES, R.string.capture_unsaved_title, FieldType.MULTILINE),
            field(AMOUNT, R.string.form_messenger_member_id_label, FieldType.NUMBER)
                .copy(constraints = FieldConstraints(scale = 2, max = BigDecimal(1000))),
            field(PRICE, R.string.form_currency_title, FieldType.MONEY),
            field(RATE, R.string.form_scan_read, FieldType.PERCENT),
            field(DATE, R.string.form_time_title, FieldType.DATE),
            field(
                CHOICE,
                R.string.form_messenger_workspace_label,
                FieldType.CHOICE
            ).copy(options = ChoiceOptions.Declared(OPTIONS)),
            field(
                TAGS,
                R.string.form_messenger_name_label,
                FieldType.MULTI_CHOICE
            ).copy(options = ChoiceOptions.Declared(OPTIONS)),
            field(FLAG, R.string.capture_action_save, FieldType.BOOLEAN),
            field(PHONE, R.string.form_messenger_kind_phone, FieldType.PHONE_E164),
            field(EMAIL, R.string.form_messenger_kind_username, FieldType.EMAIL),
            field(TELEGRAM, R.string.form_messenger_kind_id, FieldType.MSG_TELEGRAM),
            field(SLACK, R.string.form_messenger_name_label, FieldType.MSG_SLACK),
            field(BARCODE, R.string.form_scan_read_again, FieldType.BARCODE),
            field(PHOTOS, R.string.capture_photo_choose, FieldType.PHOTO).copy(required = true),
            field(VOICE, R.string.capture_audio_choose, FieldType.AUDIO)
        )

        val CALCULATIONS = listOf(
            SampleCalculation(PRICE, CalcOutputType.Money(), R.string.form_currency_title),
            SampleCalculation(AMOUNT, CalcOutputType.Number(scale = 3), R.string.form_messenger_member_id_label),
            SampleCalculation(RATE, CalcOutputType.Percent(scale = 1), R.string.form_scan_read)
        )

        private val OWNER = Owner(OwnerTable.ITEMS, "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
        private val PHOTO_POLICY = PhotoPolicy(minCount = 1, maxCount = 10)
        private val AUDIO_POLICY = AudioPolicy(maxCount = 3, maxClipDuration = 2.minutes)

        val EMPTY_MEDIA = FormMediaState(photoPolicy = PHOTO_POLICY, audioPolicy = AUDIO_POLICY)

        val WITH_MEDIA = EMPTY_MEDIA.copy(
            photos = List(2) { StoredPhoto("p$it", OWNER, PhotoMimeType.JPEG, it, Instant.EPOCH) },
            clips = listOf(StoredAudioClip("c0", OWNER, 0, 65.seconds, Instant.EPOCH))
        )

        val NO_ACTIONS = MediaActions(
            takePhoto = {},
            pickPhotos = {},
            movePhoto = { _, _ -> },
            removePhoto = {},
            record = {},
            stopRecording = {},
            pickClips = {},
            play = {},
            stopPlayback = {},
            moveClip = { _, _ -> },
            removeClip = {}
        )

        val FILLED = mapOf(
            TEXT to FieldInput.Text("Sample order 17"),
            NOTES to FieldInput.Text("First line\nSecond line"),
            AMOUNT to FieldInput.Number("12.5"),
            PRICE to FieldInput.Number("99.90"),
            RATE to FieldInput.Number("19"),
            DATE to FieldInput.Date("2026-10-06"),
            CHOICE to FieldInput.Choice("yes"),
            TAGS to FieldInput.MultiChoice(setOf("no")),
            FLAG to FieldInput.Bool(true),
            PHONE to FieldInput.Phone("+49 30 123456"),
            EMAIL to FieldInput.Text("someone@example.com"),
            TELEGRAM to FieldInput.Messenger("sample_user"),
            SLACK to FieldInput.Messenger("U012AB345CD", workspace = "example"),
            BARCODE to FieldInput.Scan(ScanJson.encode(FieldValue.Scan(ScanFormat.EAN_13, "4006381333931")))
        )

        val INVALID = mapOf(
            AMOUNT to FieldInput.Number("12,345.678"),
            PHONE to FieldInput.Phone("12"),
            EMAIL to FieldInput.Text("someone"),
            TELEGRAM to FieldInput.Messenger("1x")
        )
    }
}
