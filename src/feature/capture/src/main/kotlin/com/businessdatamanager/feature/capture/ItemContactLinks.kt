package com.businessdatamanager.feature.capture

import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactService
import com.businessdatamanager.core.data.ItemContactService
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** The contacts an item can be related to, and its links (`claude/data/common-db.md`, `item_contacts`). */
internal interface ItemContactLinks {
    fun contacts(): Flow<List<Contact>>

    suspend fun contactsOf(itemId: String): Set<String>

    /** Replaces the item's related contacts; contacts deleted meanwhile are left out. */
    suspend fun set(itemId: String, contactIds: Set<String>)
}

internal class ServiceItemContactLinks @Inject constructor(
    private val contacts: ContactService,
    private val links: ItemContactService
) : ItemContactLinks {
    override fun contacts() = contacts.observeAll()

    override suspend fun contactsOf(itemId: String) = links.contactsOf(itemId)

    override suspend fun set(itemId: String, contactIds: Set<String>) = links.setContacts(itemId, contactIds)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ItemContactModule {
    @Binds
    fun bindItemContactLinks(links: ServiceItemContactLinks): ItemContactLinks
}
