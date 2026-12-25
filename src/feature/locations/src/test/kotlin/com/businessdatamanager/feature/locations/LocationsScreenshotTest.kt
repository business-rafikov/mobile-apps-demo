package com.businessdatamanager.feature.locations

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.LocationLimits
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.FormMediaState
import com.businessdatamanager.core.forms.MediaStaging
import com.businessdatamanager.core.forms.RecordDeletion
import com.businessdatamanager.core.forms.RecordFormActions
import com.businessdatamanager.core.forms.RecordFormState
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.forms.RelatedItems
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.media.MediaActions
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.locations.form.CoordinatesControl
import com.businessdatamanager.feature.locations.form.LocationFormContent
import com.businessdatamanager.feature.locations.form.LocationFormScreen
import com.businessdatamanager.feature.locations.form.PositionChoiceDialog
import com.businessdatamanager.feature.locations.list.LocationListScreen
import com.businessdatamanager.feature.locations.list.LocationListState
import com.businessdatamanager.feature.locations.position.Measurement
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Locations section's screens (claude/dev/testing.md); the sample values are generated. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class LocationsScreenshotTest {
    private val capture = ScreenCapture("locations_")

    private val reader =
        FormReader(LocationFields.form.all, LibPhoneNumbers.create(ApplicationProvider.getApplicationContext()))
    private val zone = TimeZone.getDefault()

    @Before
    fun fixTheTimeZone() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun restoreTheTimeZone() = TimeZone.setDefault(zone)

    @Test
    fun list() = capture("list") { List(NAMES) }

    @Test
    fun listDark() = capture("list_dark", night = true) { List(NAMES) }

    @Test
    fun listLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("list_$tag", rtl = tag == "ar") { List(NAMES) }
    }

    @Test
    fun empty() = capture("empty") { List(emptyList()) }

    @Test
    fun noMatch() = capture("no_match") { List(emptyList(), "harbour", total = 3) }

    @Test
    fun form() = capture("form") { Form(existing()) }

    @Test
    fun formRtl() = capture("form_rtl", rtl = true) { Form(existing()) }

    @Test
    fun formLargestFont() = capture("form_font_2x", fontScale = 2f) { Form(existing()) }

    @Test
    fun measuring() = capture("measuring") {
        Form(RecordFormState(reader.emptyInputs(), "n"), Measurement(coordinates(accuracy = 18)))
    }

    @Test
    fun choice() = capture("choice") { PositionChoiceDialog(precise = true, {}, {}, {}) }

    @Test
    fun deleteDialog() = capture("delete") {
        Form(existing().copy(deletion = RecordDeletion(photos = 2, links = 4)))
    }

    private fun existing() = RecordFormState(
        inputs = reader.emptyInputs() + reader.inputsOf(LocationFields.values("North yard"), Locale.US),
        recordId = "1",
        lists = mapOf(
            LocationFields.COORDINATES to listOf(CoordinatesCodec.encode(coordinates("48.137154", "-11.576124"))),
            LocationFields.CONTACTS to listOf("1")
        ),
        staging = MediaStaging()
    )

    @Composable
    private fun List(names: List<String>, filter: String = "", total: Int = names.size) = LocationListScreen(
        title = stringResource(R.string.home_section_locations),
        navigation = NO_NAVIGATION,
        state = LocationListState(names.map { Location(it, it, Instant.EPOCH, Instant.EPOCH) }, total),
        filter = filter,
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )

    @Composable
    private fun Form(state: RecordFormState, measurement: Measurement? = null) = LocationFormScreen(
        title = if (state.isNew) stringResource(R.string.locations_new_title) else "North yard",
        navigation = NO_NAVIGATION,
        state = state,
        actions = RecordFormActions({ _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}),
        content = LocationFormContent(
            reader = reader,
            contacts = choice(R.string.home_section_contacts, R.string.contacts_item_choose),
            tasks = choice(R.string.home_section_tasks, R.string.tasks_item_choose),
            categories = choice(R.string.home_section_categories, R.string.categories_item_choose),
            media = FormMedia(
                FormMediaState(photoPolicy = LocationLimits.PHOTOS),
                MediaActions({}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, { _, _ -> }, {})
            ) { null },
            coordinates = CoordinatesControl(measurement, {}, {}, {}),
            createContact = { _, _ -> },
            items = { RelatedItems(stringResource(R.string.home_section_items), listOf("Delivery 12"), it) {} }
        )
    )

    @Composable
    private fun choice(label: Int, choose: Int) = RelatedChoice(
        label = stringResource(label),
        entries = listOf(SelectionEntry("1", "Ann Example") { true }),
        noneText = R.string.form_value_not_set,
        chooseText = choose
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val NAMES = listOf("Harbour office", "North yard", "Warehouse 2")
        val NO_NAVIGATION = SectionNavigation(onBack = {}, onHome = {})
    }
}
