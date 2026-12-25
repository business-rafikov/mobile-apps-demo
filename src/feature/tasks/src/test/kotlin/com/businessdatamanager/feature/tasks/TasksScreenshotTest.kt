package com.businessdatamanager.feature.tasks

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.TaskLimits
import com.businessdatamanager.core.data.TaskSeverity
import com.businessdatamanager.core.data.TaskType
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
import com.businessdatamanager.feature.tasks.form.TaskFormContent
import com.businessdatamanager.feature.tasks.form.TaskFormScreen
import com.businessdatamanager.feature.tasks.list.TaskFilter
import com.businessdatamanager.feature.tasks.list.TaskListScreen
import com.businessdatamanager.feature.tasks.list.TaskListState
import com.businessdatamanager.feature.tasks.list.TaskRow
import java.math.BigDecimal
import java.time.Instant
import java.util.Currency
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Tasks section's screens (claude/dev/testing.md); the sample values are generated. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class TasksScreenshotTest {
    private val capture = ScreenCapture("tasks_")

    private val reader =
        FormReader(TaskFields.form.all, LibPhoneNumbers.create(ApplicationProvider.getApplicationContext()))

    private val order = task("1").copy(
        description = "Order new shelves for the north warehouse",
        severity = TaskSeverity.IMPORTANT,
        type = TaskType.ISSUE,
        deadlineAt = Instant.parse("2026-12-30T09:00:00Z"),
        cost = BigDecimal("250.00"),
        assigneeId = "ann"
    )
    private val rows = listOf(
        TaskRow(order, "Ann Example"),
        TaskRow(task("2").copy(description = "Call the printer"), null),
        TaskRow(task("3", done = true).copy(description = "Sweep the yard"), null)
    )

    @Test
    fun list() = capture("list") { List(rows, TaskFilter(showDone = true)) }

    @Test
    fun listDark() = capture("list_dark", night = true) { List(rows, TaskFilter(showDone = true)) }

    @Test
    fun listRtl() = capture("list_rtl", rtl = true) { List(rows, TaskFilter(showDone = true)) }

    @Test
    fun listLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("list_$tag", rtl = tag == "ar") { List(rows, TaskFilter(showDone = true)) }
    }

    @Test
    fun empty() = capture("empty") { List(emptyList(), TaskFilter()) }

    @Test
    fun noMatch() = capture("no_match") { List(emptyList(), TaskFilter("printer"), total = 3) }

    @Test
    fun formNew() = capture("form_new") {
        Form(RecordFormState(reader.emptyInputs() + TaskFields.form.initial, "n", saveAttempted = true))
    }

    @Test
    fun form() = capture("form") { Form(existing()) }

    @Test
    fun formLargestFont() = capture("form_font_2x", fontScale = 2f) { Form(existing()) }

    @Test
    fun deleteDialog() = capture("delete") {
        Form(existing().copy(deletion = RecordDeletion(photos = 2, clips = 1)))
    }

    private fun existing() = RecordFormState(
        inputs = reader.emptyInputs() + reader.inputsOf(TaskFields.values(order), Locale.US),
        recordId = "1",
        lists = mapOf(TaskFields.ASSIGNEE to listOf("ann"), TaskFields.CONTACTS to listOf("ann")),
        staging = MediaStaging()
    )

    @Composable
    private fun List(rows: List<TaskRow>, filter: TaskFilter, total: Int = rows.size) = TaskListScreen(
        title = stringResource(R.string.home_section_tasks),
        navigation = NO_NAVIGATION,
        state = TaskListState(rows, total),
        filter = filter,
        deadlineText = { "Dec 30, 2026, 3:00 PM" },
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )

    @Composable
    private fun Form(state: RecordFormState) = TaskFormScreen(
        title = if (state.isNew) stringResource(R.string.tasks_new_title) else order.description,
        navigation = NO_NAVIGATION,
        state = state,
        actions = RecordFormActions({ _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}),
        content = TaskFormContent(
            reader = reader,
            currency = Currency.getInstance("EUR"),
            contacts = RelatedChoice(
                label = stringResource(R.string.home_section_contacts),
                entries = listOf(SelectionEntry("ann", "Ann Example") { true }),
                noneText = R.string.contacts_item_none,
                chooseText = R.string.contacts_item_choose
            ),
            media = FormMedia(
                FormMediaState(photoPolicy = TaskLimits.PHOTOS, audioPolicy = TaskLimits.AUDIO),
                MediaActions({}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, { _, _ -> }, {})
            ) { null },
            createContact = { _, _ -> { _, _ -> } },
            items = { RelatedItems(stringResource(R.string.home_section_items), listOf("Delivery 12"), it) {} }
        )
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val NO_NAVIGATION = SectionNavigation(onBack = {}, onHome = {})
    }
}
