package com.businessdatamanager.feature.contacts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactDeletionImpact
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.field.messenger.MessengerService
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.core.ui.phone.PhoneSupport
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.contacts.contact.ContactFormActions
import com.businessdatamanager.feature.contacts.contact.ContactFormContent
import com.businessdatamanager.feature.contacts.contact.ContactFormScreen
import com.businessdatamanager.feature.contacts.contact.ContactFormState
import com.businessdatamanager.feature.contacts.contact.ContactListScreen
import com.businessdatamanager.feature.contacts.contact.ContactListState
import com.businessdatamanager.feature.contacts.contact.ContactRow
import com.businessdatamanager.feature.contacts.contact.PickedContact
import com.businessdatamanager.feature.contacts.group.GroupFormActions
import com.businessdatamanager.feature.contacts.group.GroupFormScreen
import com.businessdatamanager.feature.contacts.group.GroupFormState
import com.businessdatamanager.feature.contacts.group.GroupListScreen
import com.businessdatamanager.feature.contacts.group.GroupListState
import com.businessdatamanager.feature.contacts.group.GroupRow
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Contacts and Groups screens (claude/dev/testing.md); every name and number is invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class ContactsScreenshotTest {
    private val capture = ScreenCapture("contacts_")

    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val reader = FormReader(ContactFields.all, phones)
    private val telegram = MessengerContact(ContactKind.USERNAME, "anna_example")
    private val anna = Contact(
        "a",
        "Anna Example",
        "+15555550123",
        mapOf(MessengerService.TELEGRAM to telegram),
        NOW,
        NOW,
        deviceContactKey = "k"
    )
    private val rows = listOf(
        ContactRow(anna, listOf("Customers", "Sellers")),
        ContactRow(Contact("b", "Example Trading Ltd.", null, emptyMap(), NOW, NOW), emptyList())
    )

    @Test
    fun list() = capture("list") { List(ContactListState(rows, rows.size)) }

    @Test
    fun listRtl() = capture("list_rtl", rtl = true) { List(ContactListState(rows, rows.size)) }

    @Test
    fun listLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("list_$tag", rtl = tag == "ar") { List(ContactListState(rows, rows.size)) }
    }

    @Test
    fun groupsLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("groups_$tag", rtl = tag == "ar") { Groups() }
    }

    @Test
    fun empty() = capture("empty") { List(ContactListState(emptyList(), 0)) }

    @Test
    fun form() = capture("form") { Form(existing(), isNew = false) }

    @Test
    fun formDark() = capture("form_dark", night = true) { Form(existing(), isNew = false) }

    @Test
    fun formNew() = capture("form_new", fontScale = 2f) {
        Form(ContactFormState(reader.emptyInputs(), "n", isNew = true, saveAttempted = true), isNew = true)
    }

    @Test
    fun takeOverOffer() = capture("offer") {
        Form(existing().copy(offer = PickedContact("Anna E.", "+15555550199", null)), isNew = false)
    }

    @Test
    fun deleteDialog() = capture("delete") {
        val impact = ContactDeletionImpact(assignedTasks = 2, relatedTasks = 1, relatedItems = 3)
        Form(existing().copy(deletion = impact), isNew = false)
    }

    @Test
    fun groups() = capture("groups") { Groups() }

    @Test
    fun groupForm() = capture("group_form") {
        GroupFormScreen(
            title = "Night shift",
            navigation = NO_NAVIGATION,
            state = GroupFormState(name = "Night shift", type = GroupType.WORKERS, members = 4),
            actions = GroupFormActions({}, {}, {}, {}, {}, {}, {})
        )
    }

    @Composable
    private fun Groups() = GroupListScreen(
        title = stringResource(R.string.home_section_groups),
        navigation = NO_NAVIGATION,
        state = GroupListState(
            listOf(
                GroupRow(Group("1", "Customers", GroupType.CUSTOMERS), 12),
                GroupRow(Group("2", "Night shift", GroupType.WORKERS), 0)
            ),
            2
        ),
        filter = "",
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )

    private fun existing() = ContactFormState(
        inputs = reader.emptyInputs() + reader.inputsOf(ContactFields.values(anna), Locale.US),
        contactId = "a",
        isNew = false,
        groups = setOf("1"),
        deviceKey = "k"
    )

    @Composable
    private fun List(state: ContactListState) = ContactListScreen(
        title = stringResource(R.string.home_section_contacts),
        navigation = NO_NAVIGATION,
        state = state,
        filter = "",
        phoneText = phones::formatInternational,
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )

    @Composable
    private fun Form(state: ContactFormState, isNew: Boolean) = ContactFormScreen(
        title = if (isNew) stringResource(R.string.contacts_new_title) else anna.name,
        navigation = NO_NAVIGATION,
        state = state,
        content = ContactFormContent(
            reader = reader,
            messengers = ContactFields.messengers.filter { it.type.messenger == MessengerService.TELEGRAM && !isNew },
            groupsLabel = stringResource(R.string.home_section_groups),
            groups = listOf(SelectionEntry("1", "Customers") { true }),
            phoneSupport = PhoneSupport(phones.supportedRegions()),
            phoneText = phones::formatInternational
        ),
        actions = ContactFormActions(
            onInputChange = { _, _ -> },
            onBlur = {},
            onGroupsChange = {},
            onAddMessenger = {},
            onRemoveLink = {},
            onPickPhoneContact = if (isNew) ({}) else null,
            onTakeOver = { _, _ -> },
            onResumable = {},
            onSave = {},
            onDiscard = {},
            onDelete = if (isNew) null else ({}),
            onCancelDelete = {},
            onConfirmDelete = {}
        )
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val NO_NAVIGATION = SectionNavigation(onBack = {}, onHome = {})
    }
}
