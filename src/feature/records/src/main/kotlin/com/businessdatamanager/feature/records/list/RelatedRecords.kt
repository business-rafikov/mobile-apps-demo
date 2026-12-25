package com.businessdatamanager.feature.records.list

import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryService
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactService
import com.businessdatamanager.core.data.ItemFilterService
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.LocationService
import com.businessdatamanager.core.data.RelatedFilter
import com.businessdatamanager.core.model.record.RecordId
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** The records the filter form offers, and the items linked to the chosen ones. */
internal interface RelatedRecords {
    fun contacts(): Flow<List<Contact>>

    fun categories(): Flow<List<Category>>

    fun locations(): Flow<List<Location>>

    /** `null` = the filter does not narrow the list. */
    fun items(filter: RelatedFilter): Flow<Set<RecordId>?>
}

internal class ServiceRelatedRecords @Inject constructor(
    private val contacts: ContactService,
    private val categories: CategoryService,
    private val locations: LocationService,
    private val filter: ItemFilterService
) : RelatedRecords {
    override fun contacts() = contacts.observeAll()

    override fun categories() = categories.observeAll()

    override fun locations() = locations.observeAll()

    override fun items(filter: RelatedFilter) = this.filter.observeItems(filter)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface RelatedRecordsModule {
    @Binds
    fun relatedRecords(records: ServiceRelatedRecords): RelatedRecords
}
