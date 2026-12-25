package com.businessdatamanager.feature.tasks

import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactService
import com.businessdatamanager.core.data.LocationService
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.data.TaskLinkService
import com.businessdatamanager.core.data.TaskService
import com.businessdatamanager.core.forms.ItemPicker
import com.businessdatamanager.core.forms.OpenedRecord
import com.businessdatamanager.core.forms.RecordDeletion
import com.businessdatamanager.core.forms.RecordFormStore
import com.businessdatamanager.core.media.AttachmentsOf
import com.businessdatamanager.core.model.field.RecordValues
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** The tasks as the section's list and form use them (`claude/data/common-db.md`, `tasks`). */
internal interface TaskStore : RecordFormStore {
    /** The earliest deadline first, then the tasks without a deadline, newest first. */
    fun tasks(): Flow<List<Task>>

    fun contacts(): Flow<List<Contact>>

    suspend fun related(id: String): RelatedToTask
}

/** What is linked to a task, for its export. */
internal class RelatedToTask(val contactIds: Set<String>, val items: List<String>, val locations: List<String>)

@Suppress("LongParameterList") // One service per kind of related record.
internal class ServiceTaskStore @Inject constructor(
    private val tasks: TaskService,
    private val links: TaskLinkService,
    private val contacts: ContactService,
    private val locations: LocationService,
    private val items: ItemPicker,
    attachments: AttachmentsOf
) : TaskStore {
    override val table = OwnerTable.TASKS
    private val attachments = attachments.table(table)

    override fun tasks() = tasks.observeAll()

    override fun contacts() = contacts.observeAll()

    override suspend fun related(id: String) = RelatedToTask(
        contactIds = links.contactsOf(id),
        items = items.names(links.itemsOf(id)),
        locations = links.locationsOf(id).mapNotNull { locations.get(it)?.name }
    )

    override suspend fun load(id: String): OpenedRecord? = tasks.get(id)?.let { task ->
        OpenedRecord(
            title = task.description,
            values = TaskFields.values(task),
            lists = mapOf(
                TaskFields.ASSIGNEE to listOfNotNull(task.assigneeId),
                TaskFields.CONTACTS to links.contactsOf(id).toList(),
                TaskFields.ITEMS to links.itemsOf(id).toList()
            )
        )
    }

    override suspend fun save(id: String, isNew: Boolean, values: RecordValues, lists: Map<String, List<String>>) {
        val assignee = lists[TaskFields.ASSIGNEE].orEmpty().firstOrNull()?.takeIf { contacts.get(it) != null }
        val input = TaskFields.input(values, assignee)
        // A new task exists already when an earlier try stored it but not its links.
        if (isNew && tasks.get(id) == null) tasks.create(input, id) else tasks.update(id, input)
        links.setContacts(id, lists[TaskFields.CONTACTS].orEmpty().toSet())
        links.setItems(id, items.existing(lists[TaskFields.ITEMS].orEmpty()))
    }

    override suspend fun deletion(id: String) =
        RecordDeletion(photos = attachments.photos(id).first().size, clips = attachments.clips(id).first().size)

    override suspend fun delete(id: String) = tasks.delete(id)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface TaskStoreModule {
    @Binds
    fun bindTaskStore(store: ServiceTaskStore): TaskStore
}
