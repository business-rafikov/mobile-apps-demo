package com.businessdatamanager.feature.contacts

import com.businessdatamanager.core.data.CommonLimits
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ContactInput
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.messenger.MessengerService
import com.businessdatamanager.core.model.text.TextRes

/**
 * The contact form as generated form fields (`claude/features/contacts.md`, *Contact form*): the name, the phone
 * number and one field per messaging service, validated and normalized like the field types of the same kind
 * (`claude/main/field-types.md`).
 */
internal object ContactFields {
    val NAME = FieldId("name")
    val PHONE = FieldId("phone")

    val name = FieldDefinition(
        id = NAME,
        label = TextRes(R.string.categories_name_label),
        type = FieldType.TEXT,
        required = true,
        constraints = FieldConstraints(maxLength = CommonLimits.NAME)
    )

    val phone = FieldDefinition(PHONE, TextRes(R.string.form_messenger_kind_phone), FieldType.PHONE_E164)

    /** One field per messaging service, in the order of [MessengerService]. */
    val messengers: List<FieldDefinition> = FieldType.entries.mapNotNull { type ->
        type.messenger?.let { service -> FieldDefinition(messengerId(service), TextRes(label(service)), type) }
    }

    val all: List<FieldDefinition> = listOf(name, phone) + messengers

    fun messengerId(service: MessengerService) = FieldId(service.name.lowercase())

    fun values(contact: Contact): RecordValues = buildMap {
        put(NAME, FieldValue.Text.of(contact.name))
        contact.phone?.let { put(PHONE, FieldValue.Phone(it)) }
        contact.messengers.forEach { (service, value) -> put(messengerId(service), FieldValue.Messenger(value)) }
    }

    fun input(values: RecordValues, deviceContactKey: String?) = ContactInput(
        name = (values[NAME] as FieldValue.Text).value.trim(),
        phone = (values[PHONE] as? FieldValue.Phone)?.value,
        messengers = messengers.mapNotNull { field ->
            (values[field.id] as? FieldValue.Messenger)?.let { requireNotNull(field.type.messenger) to it.contact }
        }.toMap(),
        deviceContactKey = deviceContactKey
    )

    private fun label(service: MessengerService): Int = when (service) {
        MessengerService.WHATSAPP -> R.string.contacts_messenger_whatsapp
        MessengerService.TELEGRAM -> R.string.contacts_messenger_telegram
        MessengerService.WECHAT -> R.string.contacts_messenger_wechat
        MessengerService.FACEBOOK -> R.string.contacts_messenger_facebook
        MessengerService.SNAPCHAT -> R.string.contacts_messenger_snapchat
        MessengerService.ZALO -> R.string.contacts_messenger_zalo
        MessengerService.LINE -> R.string.contacts_messenger_line
        MessengerService.KAKAOTALK -> R.string.contacts_messenger_kakaotalk
        MessengerService.VIBER -> R.string.contacts_messenger_viber
        MessengerService.DISCORD -> R.string.contacts_messenger_discord
        MessengerService.SLACK -> R.string.contacts_messenger_slack
        MessengerService.GENERAL -> R.string.contacts_messenger_other
    }
}
