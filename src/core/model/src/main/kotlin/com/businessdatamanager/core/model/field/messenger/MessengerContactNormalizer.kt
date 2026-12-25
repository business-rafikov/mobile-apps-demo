package com.businessdatamanager.core.model.field.messenger

import com.businessdatamanager.core.model.field.PhoneNumbers

/** Why a messenger input could not be turned into a [MessengerContact]. */
enum class MessengerInputError {
    EMPTY,
    PHONE_NOT_SUPPORTED,
    INVALID_PHONE,
    INVALID_USERNAME,
    INVALID_LINK,
    INVALID_WORKSPACE,
    INVALID_MESSENGER_NAME
}

/** Result of [MessengerContactNormalizer.normalize]. */
sealed interface MessengerInput {
    data class Valid(val contact: MessengerContact) : MessengerInput

    data class Invalid(val error: MessengerInputError) : MessengerInput
}

/**
 * Turns what the user typed or pasted into a normalized [MessengerContact] (`claude/main/field-types.md`,
 * *Messenger contacts*): trims, removes a leading `@`, extracts the identifier from a profile link, decides between
 * phone number and username, lowercases case-insensitive usernames and validates the result.
 */
class MessengerContactNormalizer(private val phoneNumbers: PhoneNumbers) {
    /**
     * @param kindHint the user's choice in the Phone number / Username selector; `null` = detect from the input
     *   (a leading `+` means phone number)
     * @param defaultRegion region for phone numbers entered without `+`
     * @param workspace the Slack workspace field (`MSG_SLACK` only)
     * @param messengerName the messenger-name field (`MSG_GENERAL` only)
     */
    fun normalize(
        service: MessengerService,
        input: String,
        kindHint: ContactKind?,
        defaultRegion: String,
        workspace: String? = null,
        messengerName: String? = null
    ): MessengerInput {
        val raw = input.trim()
        val link = if (looksLikeLink(raw)) parseLink(service, raw) else null
        return when {
            raw.isEmpty() -> MessengerInput.Invalid(MessengerInputError.EMPTY)

            looksLikeLink(raw) && link == null -> MessengerInput.Invalid(MessengerInputError.INVALID_LINK)

            link != null -> build(service, link.identifier, link.kind, defaultRegion, link.workspace, messengerName)

            else -> {
                val kind = kindHint ?: if (raw.startsWith("+")) ContactKind.PHONE else ContactKind.USERNAME
                build(service, raw, kind, defaultRegion, workspace, messengerName)
            }
        }
    }

    private fun build(
        service: MessengerService,
        identifier: String,
        kind: ContactKind,
        defaultRegion: String,
        workspace: String?,
        messengerName: String?
    ): MessengerInput {
        val extraError = extraFieldError(service, workspace, messengerName)
        val result = when {
            extraError != null -> MessengerInput.Invalid(extraError)
            kind == ContactKind.PHONE -> phone(service, identifier, defaultRegion)
            else -> username(service, identifier)
        }
        return if (result is MessengerInput.Valid) {
            MessengerInput.Valid(
                result.contact.copy(
                    workspace = workspace?.trim()?.lowercase()?.takeIf { service == MessengerService.SLACK },
                    messengerName = messengerName?.trim()?.takeIf { service == MessengerService.GENERAL }
                )
            )
        } else {
            result
        }
    }

    private fun extraFieldError(service: MessengerService, workspace: String?, name: String?): MessengerInputError? =
        when (service) {
            MessengerService.SLACK ->
                MessengerInputError.INVALID_WORKSPACE.takeUnless {
                    MessengerService.SLACK_WORKSPACE.accepts(workspace.orEmpty().trim().lowercase())
                }

            MessengerService.GENERAL ->
                MessengerInputError.INVALID_MESSENGER_NAME.takeUnless {
                    name.orEmpty().trim().length in 1..MessengerService.GENERAL_NAME_MAX_LENGTH
                }

            else -> null
        }

    private fun phone(service: MessengerService, input: String, defaultRegion: String): MessengerInput =
        if (service.acceptsPhone) {
            phoneNumbers.toE164(input, defaultRegion)
                ?.let { MessengerInput.Valid(MessengerContact(ContactKind.PHONE, it)) }
                ?: MessengerInput.Invalid(MessengerInputError.INVALID_PHONE)
        } else {
            MessengerInput.Invalid(MessengerInputError.PHONE_NOT_SUPPORTED)
        }

    private fun username(service: MessengerService, input: String): MessengerInput {
        val stripped = input.removePrefix("@")
        val normalized = if (service.caseInsensitive) stripped.lowercase() else stripped
        return if (service.username.accepts(normalized)) {
            MessengerInput.Valid(MessengerContact(ContactKind.USERNAME, normalized))
        } else {
            MessengerInput.Invalid(MessengerInputError.INVALID_USERNAME)
        }
    }

    private fun parseLink(service: MessengerService, input: String): ParsedLink? {
        val match = service.profileLink?.matchEntire(input) ?: return null
        return when (service) {
            MessengerService.WHATSAPP -> ParsedLink(ContactKind.PHONE, "+" + match.groupValues[1])
            MessengerService.SLACK -> ParsedLink(ContactKind.USERNAME, match.groupValues[2], match.groupValues[1])
            else -> ParsedLink(ContactKind.USERNAME, match.groupValues[1])
        }
    }

    private fun looksLikeLink(input: String): Boolean =
        input.contains("/") || input.startsWith("http", ignoreCase = true)

    private data class ParsedLink(val kind: ContactKind, val identifier: String, val workspace: String? = null)
}
