package com.businessdatamanager.feature.tasks.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.ItemChoice
import com.businessdatamanager.core.forms.ItemChoiceField
import com.businessdatamanager.core.forms.RecordFormMessages
import com.businessdatamanager.core.forms.ReturnedContact
import com.businessdatamanager.core.forms.actions
import com.businessdatamanager.core.forms.contactChoice
import com.businessdatamanager.core.forms.mediaState
import com.businessdatamanager.core.forms.rememberAttachmentLaunchers
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.tasks.TaskFields
import com.businessdatamanager.feature.tasks.form.TaskFormContent
import com.businessdatamanager.feature.tasks.form.TaskFormScreen
import com.businessdatamanager.feature.tasks.form.TaskFormViewModel
import com.businessdatamanager.feature.tasks.list.TaskListScreen
import com.businessdatamanager.feature.tasks.list.TaskListViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.serialization.Serializable

/** The Tasks section's list (`claude/main/ui.md`, *Section lists*). */
@Serializable
data object TasksRoute

/** The form of a task: empty for a new one, or the task [recordId] (the view model's argument). */
@Serializable
data class TaskFormRoute(val recordId: String? = null)

/** The displayed names of the sections the Tasks screens show. */
class TaskTitles(
    @param:StringRes val tasks: Int,
    @param:StringRes val contacts: Int,
    @param:StringRes val items: Int,
    @param:StringRes val locations: Int
)

/**
 * The Tasks section (`claude/features/tasks.md`).
 *
 * @param onOpen opens the form of a task (`null` = a new one)
 * @param onExport opens the export screen
 * @param createContact opens the contact form from a contact selection list
 */
fun NavGraphBuilder.tasksScreens(
    titles: TaskTitles,
    navigation: SectionNavigation,
    onOpen: (String?) -> Unit,
    onExport: () -> Unit,
    createContact: CreateContact
) {
    composable<TasksRoute> { TaskList(hiltViewModel(), titles, navigation, onOpen, onExport) }
    composable<TaskFormRoute> { entry ->
        val viewModel: TaskFormViewModel = hiltViewModel()
        ReturnedContact(entry, viewModel::onContactReturned)
        TaskForm(viewModel, titles, navigation, createContact)
    }
}

@Composable
private fun TaskList(
    viewModel: TaskListViewModel,
    titles: TaskTitles,
    navigation: SectionNavigation,
    onOpen: (String?) -> Unit,
    onExport: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val locale = formattingLocale()
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    val format = remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .withZone(ZoneId.systemDefault())
    }
    TaskListScreen(
        title = stringResource(titles.tasks),
        navigation = navigation,
        state = state,
        filter = filter,
        deadlineText = { deadline: Instant -> format.format(deadline) },
        onFilterChange = viewModel::onFilterChange,
        onAddNew = { onOpen(null) },
        onExport = {
            viewModel.export(titles)
            onExport()
        },
        onOpen = onOpen
    )
}

@Composable
private fun TaskForm(
    viewModel: TaskFormViewModel,
    titles: TaskTitles,
    navigation: SectionNavigation,
    createContact: CreateContact
) {
    val state by viewModel.state.collectAsState()
    val savedTitle by viewModel.savedTitle.collectAsState()
    val currency by viewModel.currency.collectAsState()
    val fold by viewModel.foldDiacritics.collectAsState()
    val contacts by viewModel.contacts.collectAsState()
    val locale = formattingLocale()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    RecordFormMessages(viewModel, snackbar, onClose = navigation.onBack)
    val launchers = rememberAttachmentLaunchers(viewModel.attachments)
    val itemChoice = ItemChoice(stringResource(titles.items), viewModel.items, viewModel.phones, currency, fold)
    TaskFormScreen(
        title = if (state.isNew) stringResource(R.string.tasks_new_title) else savedTitle.orEmpty(),
        navigation = navigation,
        state = state,
        actions = viewModel.actions(),
        content = TaskFormContent(
            reader = viewModel.reader,
            currency = currency,
            contacts = contactChoice(stringResource(titles.contacts), contacts, fold, viewModel.phones),
            media = FormMedia(viewModel.attachments.mediaState(), launchers.actions) { id ->
                viewModel.attachments.editor.thumbnail(id)?.asImageBitmap()
            },
            createContact = { list, single ->
                CreateContact { name, fromPhone ->
                    viewModel.awaitContact(list, single)
                    createContact.open(name, fromPhone)
                }
            },
            items = { enabled ->
                ItemChoiceField(itemChoice, state.ids(TaskFields.ITEMS), enabled) {
                    viewModel.onListChange(TaskFields.ITEMS, it)
                }
            }
        ),
        snackbar = snackbar
    )
    launchers.Dialogs()
}
