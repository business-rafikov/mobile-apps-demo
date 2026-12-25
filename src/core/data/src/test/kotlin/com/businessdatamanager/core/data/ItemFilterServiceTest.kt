package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The items linked to chosen common records (`claude/features/records.md`, *Filter form*). */
@RunWith(RobolectricTestRunner::class)
class ItemFilterServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val filter by lazy { ItemFilterService(data.source) }
    private val first = RecordId.random()
    private val second = RecordId.random()

    @After
    fun tearDown() = data.close()

    private suspend fun items(related: RelatedFilter) = filter.observeItems(related).first()

    @Test
    fun anEmptyFilterDoesNotNarrow() = runBlocking {
        assertNull(items(RelatedFilter()))
    }

    @Test
    fun oneChosenContactIsEnough() = runBlocking {
        val anna = data.contacts.create(ContactInput("Anna"))
        val ben = data.contacts.create(ContactInput("Ben"))
        data.itemContacts.setContacts(first.value, setOf(anna.id))
        data.itemContacts.setContacts(second.value, setOf(ben.id))

        assertEquals(setOf(first), items(RelatedFilter(contacts = setOf(anna.id))))
        assertEquals(setOf(first, second), items(RelatedFilter(contacts = setOf(anna.id, ben.id))))
    }

    @Test
    fun aCategoryStandsForItsSubCategoriesButNotForItsParent() = runBlocking {
        val tools = data.categories.create("Tools")
        val hammers = data.categories.create("Hammers", parentId = tools.id)
        data.itemCategories.setCategories(first, setOf(hammers.id))
        data.itemCategories.setCategories(second, setOf(tools.id))

        assertEquals(setOf(first, second), items(RelatedFilter(categories = setOf(tools.id))))
        assertEquals(setOf(first), items(RelatedFilter(categories = setOf(hammers.id))))
    }

    @Test
    fun taskTypesMatchThroughTheLinkedTasks() = runBlocking {
        val issue = data.tasks().create(TaskInput("Repair", type = TaskType.ISSUE, isDone = true))
        val task = data.tasks().create(TaskInput("Deliver"))
        data.taskLinks.setItems(issue.id, setOf(first.value))
        data.taskLinks.setItems(task.id, setOf(first.value, second.value))

        assertEquals(setOf(first), items(RelatedFilter(taskTypes = setOf(TaskType.ISSUE))))
        assertEquals(setOf(first, second), items(RelatedFilter(taskTypes = TaskType.entries.toSet())))
    }

    @Test
    fun everyKindInUseMustMatch() = runBlocking {
        val anna = data.contacts.create(ContactInput("Anna"))
        val tools = data.categories.create("Tools")
        data.itemContacts.setContacts(first.value, setOf(anna.id))
        data.itemContacts.setContacts(second.value, setOf(anna.id))
        data.itemCategories.setCategories(second, setOf(tools.id))

        val both = RelatedFilter(contacts = setOf(anna.id), categories = setOf(tools.id))

        assertEquals(setOf(second), items(both))
        data.itemCategories.setCategories(second, emptySet())
        assertEquals(emptySet<RecordId>(), items(both))
    }

    @Test
    fun locationsMatchThroughTheirLinkedItems() = runBlocking {
        val yard = data.locations().create(LocationInput("Yard"))
        val item = Validation.newId()
        data.locationLinks.setItems(yard.id, setOf(item))

        assertEquals(setOf(item), items(RelatedFilter(locations = setOf(yard.id)))?.map { it.value }?.toSet())
    }
}
