package com.businessdatamanager.core.model.field

import com.businessdatamanager.core.model.field.messenger.MessengerContactNormalizer
import com.businessdatamanager.core.model.field.messenger.MessengerInput

/** `PHONE`, `PHONE_E164` and all `MSG_*` types. */
internal class ContactChecks(private val phoneNumbers: PhoneNumbers) : ValueCheck {
    private val normalizer = MessengerContactNormalizer(phoneNumbers)

    override fun check(context: CheckContext, value: FieldValue): List<ValidationError> {
        val type = context.definition.type
        return when {
            value is FieldValue.Phone && type == FieldType.PHONE -> asEntered(value.value)
            value is FieldValue.Phone && type == FieldType.PHONE_E164 -> e164(value.value, context.region)
            value is FieldValue.Messenger && type.messenger != null -> messenger(type, value, context.region)
            else -> wrongType()
        }
    }

    private fun asEntered(phone: String): List<ValidationError> = listOfNotNull(
        ValidationError.INVALID_PHONE.takeUnless { PHONE_AS_ENTERED.matches(phone) && phone.any { it.isDigit() } }
    )

    private fun e164(phone: String, region: String): List<ValidationError> =
        listOfNotNull(ValidationError.INVALID_PHONE.takeUnless { phoneNumbers.toE164(phone, region) == phone })

    // A stored contact is valid when normalizing it again gives the same contact.
    private fun messenger(type: FieldType, value: FieldValue.Messenger, region: String): List<ValidationError> {
        val contact = value.contact
        val again = normalizer.normalize(
            service = requireNotNull(type.messenger),
            input = contact.identifier,
            kindHint = contact.kind,
            defaultRegion = region,
            workspace = contact.workspace,
            messengerName = contact.messengerName
        )
        return listOfNotNull(
            ValidationError.INVALID_MESSENGER_CONTACT.takeUnless {
                again ==
                    MessengerInput.Valid(contact)
            }
        )
    }

    private companion object {
        val PHONE_AS_ENTERED = Regex("[0-9+\\-() ]+")
    }
}
