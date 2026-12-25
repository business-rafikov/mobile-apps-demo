package com.businessdatamanager.core.model.field.messenger

/** Whether a messenger contact is identified by a phone number or by a username / ID. */
enum class ContactKind { PHONE, USERNAME }

/**
 * A normalized messenger contact (`claude/main/field-types.md`, *Messenger contacts*).
 *
 * @property identifier E.164 phone number (always starts with `+`) or the normalized username / ID
 * @property workspace the Slack workspace subdomain, only for `MSG_SLACK`
 * @property messengerName the service name typed by the user, only for `MSG_GENERAL`
 */
data class MessengerContact(
    val kind: ContactKind,
    val identifier: String,
    val workspace: String? = null,
    val messengerName: String? = null
)
