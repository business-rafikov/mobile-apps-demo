package com.businessdatamanager.feature.contacts

import android.database.SQLException
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactDeletionImpact
import com.businessdatamanager.core.data.ContactInput
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.data.GroupType
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

internal val NOW: Instant = Instant.parse("2026-10-21T10:00:00Z")

/** Contacts, groups, memberships and drafts in memory; [failing] makes saves fail. */
@Suppress("TooManyFunctions") // One fake for the three stores of the module.
internal class FakeContactsStore :
    ContactsStore,
    ContactDrafts,
    GroupStore {
    val contactList = MutableStateFlow<List<Contact>>(emptyList())
    val groupList = MutableStateFlow<List<Group>>(emptyList())
    val membershipMap = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val drafts = linkedMapOf<String, ContactDraft>()
    var failing = false
    var failingDrafts = false
    var unreadableDrafts = false
    var assignedTasks = 0

    override fun contacts() = contactList

    override fun groups() = groupList

    override fun memberships() = membershipMap

    override suspend fun contact(id: String) = contactList.value.firstOrNull { it.id == id }

    override suspend fun contactByDeviceKey(key: String) = contactList.value.firstOrNull { it.deviceContactKey == key }

    override suspend fun groupsOf(contactId: String) = membershipMap.value[contactId].orEmpty()

    override suspend fun saveContact(id: String, isNew: Boolean, input: ContactInput, groupIds: Set<String>) {
        if (failing) throw SQLException("disk full")
        val contact = Contact(id, input.name, input.phone, input.messengers, NOW, NOW, input.deviceContactKey)
        contactList.value = contactList.value.filterNot { it.id == id } + contact
        membershipMap.value = membershipMap.value + (id to groupIds)
    }

    override suspend fun contactImpact(id: String) =
        ContactDeletionImpact(assignedTasks, relatedTasks = 0, relatedItems = 0)

    override suspend fun deleteContact(id: String) {
        contactList.value = contactList.value.filterNot { it.id == id }
        membershipMap.value = membershipMap.value - id
    }

    override suspend fun group(id: String) = groupList.value.firstOrNull { it.id == id }

    override suspend fun memberCount(groupId: String) = membershipMap.value.values.count { groupId in it }

    override suspend fun saveGroup(id: String?, name: String, type: GroupType) {
        if (failing) throw SQLException("disk full")
        val group = Group(id ?: "g${groupList.value.size}", name, type)
        groupList.value = groupList.value.filterNot { it.id == group.id } + group
    }

    override suspend fun deleteGroup(id: String) {
        groupList.value = groupList.value.filterNot { it.id == id }
    }

    override suspend fun draft(contactId: String) = readDrafts()[contactId]

    override suspend fun newestNewDraft(exceptId: String) =
        readDrafts().values.filter { it.isNew && it.contactId != exceptId }.maxByOrNull { it.updatedAt }

    override suspend fun saveDraft(contactId: String, valuesJson: String, isNew: Boolean) {
        drafts[contactId] = ContactDraft(contactId, valuesJson, NOW, isNew)
    }

    override suspend fun deleteDraft(contactId: String) {
        if (failingDrafts) throw SQLException("disk full")
        drafts.remove(contactId)
    }

    private fun readDrafts(): Map<String, ContactDraft> =
        if (unreadableDrafts) throw SQLException("disk I/O error") else drafts
}
