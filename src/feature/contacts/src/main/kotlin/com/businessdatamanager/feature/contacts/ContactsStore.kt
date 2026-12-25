package com.businessdatamanager.feature.contacts

import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactDeletionImpact
import com.businessdatamanager.core.data.ContactInput
import com.businessdatamanager.core.data.ContactService
import com.businessdatamanager.core.data.DraftService
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.data.GroupService
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.data.Owner
import com.businessdatamanager.core.data.OwnerTable
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** A stored draft of a contact form (`claude/data/common-db.md`, `drafts`). */
internal data class ContactDraft(
    val contactId: String,
    val valuesJson: String,
    val updatedAt: Instant,
    val isNew: Boolean
)

/** Contacts and their groups as the Contacts section uses them (`claude/data/common-db.md`). */
internal interface ContactsStore {
    fun contacts(): Flow<List<Contact>>

    fun groups(): Flow<List<Group>>

    /** Every contact's groups. */
    fun memberships(): Flow<Map<String, Set<String>>>

    suspend fun contact(id: String): Contact?

    suspend fun contactByDeviceKey(key: String): Contact?

    suspend fun groupsOf(contactId: String): Set<String>

    /** Creates ([isNew]) or updates the contact, then replaces its groups; deletes its draft. */
    suspend fun saveContact(id: String, isNew: Boolean, input: ContactInput, groupIds: Set<String>)

    suspend fun contactImpact(id: String): ContactDeletionImpact

    suspend fun deleteContact(id: String)
}

/** The drafts of the contact form (`claude/data/common-db.md`, `drafts`). */
internal interface ContactDrafts {
    suspend fun draft(contactId: String): ContactDraft?

    /** The newest draft of a new contact other than [exceptId]. */
    suspend fun newestNewDraft(exceptId: String): ContactDraft?

    suspend fun saveDraft(contactId: String, valuesJson: String, isNew: Boolean)

    suspend fun deleteDraft(contactId: String)
}

/** The groups as the Groups section uses them (`claude/data/common-db.md`, `groups`). */
internal interface GroupStore {
    fun groups(): Flow<List<Group>>

    /** The possible members. */
    fun contacts(): Flow<List<Contact>>

    /** Every contact's groups. */
    fun memberships(): Flow<Map<String, Set<String>>>

    suspend fun group(id: String): Group?

    suspend fun memberCount(groupId: String): Int

    suspend fun saveGroup(id: String?, name: String, type: GroupType)

    suspend fun deleteGroup(id: String)
}

internal class ServiceContactsStore @Inject constructor(
    private val contacts: ContactService,
    private val groups: GroupService
) : ContactsStore {
    override fun contacts() = contacts.observeAll()

    override fun groups() = groups.observeAll()

    override fun memberships() = groups.observeMemberships()

    override suspend fun contact(id: String) = contacts.get(id)

    override suspend fun contactByDeviceKey(key: String) = contacts.byDeviceContactKey(key)

    override suspend fun groupsOf(contactId: String) = groups.groupsOf(contactId)

    override suspend fun saveContact(id: String, isNew: Boolean, input: ContactInput, groupIds: Set<String>) {
        if (isNew) contacts.create(input, id) else contacts.update(id, input)
        groups.setGroups(id, groupIds)
    }

    override suspend fun contactImpact(id: String) = contacts.deletionImpact(id)

    override suspend fun deleteContact(id: String) = contacts.delete(id)
}

internal class ServiceContactDrafts @Inject constructor(private val drafts: DraftService) : ContactDrafts {
    override suspend fun draft(contactId: String) =
        drafts.load(Owner.contact(contactId))?.let { ContactDraft(contactId, it.valuesJson, it.updatedAt, it.isNew) }

    override suspend fun newestNewDraft(exceptId: String) = drafts.observe(OwnerTable.CONTACTS).first()
        .firstOrNull { it.isNew && it.owner.id != exceptId }
        ?.let { ContactDraft(it.owner.id, it.valuesJson, it.updatedAt, isNew = true) }

    override suspend fun saveDraft(contactId: String, valuesJson: String, isNew: Boolean) =
        drafts.save(Owner.contact(contactId), isNew, valuesJson)

    override suspend fun deleteDraft(contactId: String) = drafts.delete(Owner.contact(contactId))
}

internal class ServiceGroupStore @Inject constructor(
    private val groups: GroupService,
    private val contacts: ContactService
) : GroupStore {
    override fun groups() = groups.observeAll()

    override fun contacts() = contacts.observeAll()

    override fun memberships() = groups.observeMemberships()

    override suspend fun group(id: String) = groups.get(id)

    override suspend fun memberCount(groupId: String) = groups.memberCount(groupId)

    override suspend fun saveGroup(id: String?, name: String, type: GroupType) {
        if (id == null) groups.create(name, type) else groups.update(id, name, type)
    }

    override suspend fun deleteGroup(id: String) = groups.delete(id)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ContactsModule {
    @Binds
    fun bindContactsStore(store: ServiceContactsStore): ContactsStore

    @Binds
    fun bindContactDrafts(drafts: ServiceContactDrafts): ContactDrafts

    @Binds
    fun bindGroupStore(store: ServiceGroupStore): GroupStore
}
