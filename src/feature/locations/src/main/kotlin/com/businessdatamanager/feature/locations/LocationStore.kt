package com.businessdatamanager.feature.locations

import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryService
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactService
import com.businessdatamanager.core.data.Coordinates
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.LocationInput
import com.businessdatamanager.core.data.LocationLinkService
import com.businessdatamanager.core.data.LocationService
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.Task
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

/** The locations as the section's list and form use them (`claude/data/common-db.md`, `locations`). */
internal interface LocationStore : RecordFormStore {
    /** Unsorted. */
    fun locations(): Flow<List<Location>>

    fun contacts(): Flow<List<Contact>>

    fun tasks(): Flow<List<Task>>

    fun categories(): Flow<List<Category>>

    suspend fun related(id: String): RelatedToLocation
}

/**
 * What belongs to a location, for its export.
 *
 * @property latest the newest coordinates; `null` = none
 */
internal class RelatedToLocation(val latest: Coordinates?, val contactIds: Set<String>, val categoryIds: Set<String>)

@Suppress("LongParameterList") // One service per kind of related record.
internal class ServiceLocationStore @Inject constructor(
    private val locations: LocationService,
    private val links: LocationLinkService,
    private val contacts: ContactService,
    private val tasks: TaskService,
    private val categories: CategoryService,
    private val items: ItemPicker,
    attachments: AttachmentsOf
) : LocationStore {
    override val table = OwnerTable.LOCATIONS
    private val attachments = attachments.table(table)

    override fun locations() = locations.observeAll()

    override fun contacts() = contacts.observeAll()

    override fun tasks() = tasks.observeAll()

    override fun categories() = categories.observeAll()

    override suspend fun related(id: String) = RelatedToLocation(
        latest = locations.coordinatesOf(id).maxByOrNull { it.takenAt },
        contactIds = links.contactsOf(id),
        categoryIds = links.categoriesOf(id)
    )

    override suspend fun load(id: String): OpenedRecord? = locations.get(id)?.let { location ->
        OpenedRecord(
            title = location.name,
            values = LocationFields.values(location.name),
            lists = mapOf(
                LocationFields.COORDINATES to locations.coordinatesOf(id).map(CoordinatesCodec::encode),
                LocationFields.CONTACTS to links.contactsOf(id).toList(),
                LocationFields.TASKS to links.tasksOf(id).toList(),
                LocationFields.CATEGORIES to links.categoriesOf(id).toList(),
                LocationFields.ITEMS to links.itemsOf(id).toList()
            )
        )
    }

    override suspend fun save(id: String, isNew: Boolean, values: RecordValues, lists: Map<String, List<String>>) {
        fun chosen(name: String) = lists[name].orEmpty().toSet()
        val coordinates = lists[LocationFields.COORDINATES].orEmpty().mapNotNull(CoordinatesCodec::decode)
        val input = LocationInput(LocationFields.name(values), coordinates)
        // A new location exists already when an earlier try stored it but not its links.
        if (isNew && locations.get(id) == null) locations.create(input, id) else locations.update(id, input)
        links.setContacts(id, chosen(LocationFields.CONTACTS))
        links.setTasks(id, chosen(LocationFields.TASKS))
        links.setCategories(id, chosen(LocationFields.CATEGORIES))
        links.setItems(id, items.existing(chosen(LocationFields.ITEMS)))
    }

    override suspend fun deletion(id: String) =
        RecordDeletion(photos = attachments.photos(id).first().size, links = locations.linkedRecords(id))

    override suspend fun delete(id: String) = locations.delete(id)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface LocationStoreModule {
    @Binds
    fun bindLocationStore(store: ServiceLocationStore): LocationStore
}
