package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.ContactEntity
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.field.messenger.MessengerService
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Contacts, common to every domain app (`claude/data/common-db.md`, `contacts`). Messenger values are validated with
 * the rules of the `MSG_*` field types (`claude/main/field-types.md`); the form normalizes the input before.
 */
class ContactService internal constructor(
    private val source: CommonDatabaseSource,
    private val drafts: DraftService,
    private val clock: Clock
) {
    /** @param id the ID for the new contact, e.g. the one its draft used */
    suspend fun create(input: ContactInput, id: String = Validation.newId()): Contact {
        Validation.requireUuid(id, "id")
        val now = clock.instant()
        val entity = entity(id, input, createdAt = now, updatedAt = now, deviceContactKey = freeKey(id, input))
        source.database().contacts().insert(entity)
        drafts.delete(Owner.contact(id))
        return entity.toModel()
    }

    suspend fun update(id: String, input: ContactInput): Contact {
        val dao = source.database().contacts()
        val current = requireNotNull(dao.byId(id)) { "unknown contact" }
        val entity = entity(id, input, current.createdAt, clock.instant(), deviceContactKey = freeKey(id, input))
        dao.update(entity)
        drafts.delete(Owner.contact(id))
        return entity.toModel()
    }

    suspend fun get(id: String): Contact? = source.database().contacts().byId(id)?.toModel()

    /** Unsorted: the UI sorts with the locale collator (`claude/main/localization.md` §5). */
    fun observeAll(): Flow<List<Contact>> = flow {
        source.database().contacts().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    /** Tasks assigned to the contact: when > 0, the UI warns before deleting (`claude/data/common-db.md`). */
    suspend fun assignedTaskCount(id: String): Int = source.database().contacts().assignedTaskCount(id)

    /** What deleting the contact would affect; the UI warns when it is in use (`claude/data/common-db.md`). */
    suspend fun deletionImpact(id: String): ContactDeletionImpact {
        val dao = source.database().contacts()
        return ContactDeletionImpact(dao.assignedTaskCount(id), dao.relatedTaskCount(id), dao.relatedItemCount(id))
    }

    /** The contact copied from the phone contact with this lookup key, if any (*Copy from phone contacts*). */
    suspend fun byDeviceContactKey(key: String): Contact? =
        source.database().contacts().byDeviceContactKey(key)?.toModel()

    /** Deletes the contact and its draft; its tasks stay, without it as assignee or related contact. */
    suspend fun delete(id: String) {
        source.database().contacts().delete(id)
        drafts.delete(Owner.contact(id))
    }

    suspend fun deleteAll() = source.database().contacts().deleteAll()

    /**
     * The phone contact's key to store: never one longer than the column allows (never truncated, which could match a
     * different phone contact) and never one another contact already has; the contact is then saved without the link.
     */
    private suspend fun freeKey(id: String, input: ContactInput): String? {
        val key = input.deviceContactKey?.takeIf { it.isNotEmpty() && it.length <= Validation.MAX_DEVICE_CONTACT_KEY }
            ?: return null
        val owner = source.database().contacts().byDeviceContactKey(key)
        return key.takeIf { owner == null || owner.id == id }
    }
}

private fun entity(
    id: String,
    input: ContactInput,
    createdAt: java.time.Instant,
    updatedAt: java.time.Instant,
    deviceContactKey: String?
) = ContactEntity(
    id = id,
    name = Validation.text(input.name, Validation.MAX_NAME, "name"),
    phone = input.phone?.also { Validation.requireE164(it, "phone") },
    whatsapp = identifier(input, MessengerService.WHATSAPP),
    telegram = identifier(input, MessengerService.TELEGRAM),
    wechat = identifier(input, MessengerService.WECHAT),
    facebook = identifier(input, MessengerService.FACEBOOK),
    snapchat = identifier(input, MessengerService.SNAPCHAT),
    zalo = identifier(input, MessengerService.ZALO),
    line = identifier(input, MessengerService.LINE),
    kakaotalk = identifier(input, MessengerService.KAKAOTALK),
    viber = identifier(input, MessengerService.VIBER),
    discord = identifier(input, MessengerService.DISCORD),
    slackWorkspace = input.messengers[MessengerService.SLACK]?.workspace,
    slackMemberId = identifier(input, MessengerService.SLACK),
    generalMessenger = input.messengers[MessengerService.GENERAL]?.messengerName,
    generalId = identifier(input, MessengerService.GENERAL),
    deviceContactKey = deviceContactKey,
    createdAt = createdAt,
    updatedAt = updatedAt
)

/** The validated identifier of [service], or `null` when the contact has none. */
private fun identifier(input: ContactInput, service: MessengerService): String? {
    val contact = input.messengers[service] ?: return null
    when (contact.kind) {
        ContactKind.PHONE -> {
            require(service.acceptsPhone) { "$service has no phone numbers" }
            Validation.requireE164(contact.identifier, "$service")
        }

        ContactKind.USERNAME -> require(service.username.accepts(contact.identifier)) { "invalid $service id" }
    }
    val workspace = contact.workspace
    if (service == MessengerService.SLACK) {
        require(workspace != null && MessengerService.SLACK_WORKSPACE.accepts(workspace)) { "invalid workspace" }
    } else {
        require(workspace == null) { "workspace only for Slack" }
    }
    val name = contact.messengerName
    if (service == MessengerService.GENERAL) {
        require(name != null && name.length in 1..MessengerService.GENERAL_NAME_MAX_LENGTH) { "invalid name" }
    } else {
        require(name == null) { "messenger name only for MSG_GENERAL" }
    }
    return contact.identifier
}

private fun ContactEntity.toModel(): Contact {
    val messengers = listOfNotNull(
        messenger(MessengerService.WHATSAPP, whatsapp),
        messenger(MessengerService.TELEGRAM, telegram),
        messenger(MessengerService.WECHAT, wechat),
        messenger(MessengerService.FACEBOOK, facebook),
        messenger(MessengerService.SNAPCHAT, snapchat),
        messenger(MessengerService.ZALO, zalo),
        messenger(MessengerService.LINE, line),
        messenger(MessengerService.KAKAOTALK, kakaotalk),
        messenger(MessengerService.VIBER, viber),
        messenger(MessengerService.DISCORD, discord),
        messenger(MessengerService.SLACK, slackMemberId, workspace = slackWorkspace),
        messenger(MessengerService.GENERAL, generalId, messengerName = generalMessenger)
    ).toMap()
    return Contact(id, name, phone, messengers, createdAt, updatedAt, deviceContactKey)
}

// A phone number always starts with '+', and no username can (claude/main/field-types.md).
private fun messenger(
    service: MessengerService,
    identifier: String?,
    workspace: String? = null,
    messengerName: String? = null
): Pair<MessengerService, MessengerContact>? = identifier?.let {
    val kind = if (it.startsWith("+")) ContactKind.PHONE else ContactKind.USERNAME
    service to MessengerContact(kind, it, workspace, messengerName)
}
