package com.businessdatamanager.core.model.field.messenger

/**
 * The messaging services behind the `MSG_*` field types, with their identifier rules as specified in
 * `claude/main/field-types.md` (*Messenger contacts*, checked 2026-10-02). Update both together when a service
 * changes its rules.
 *
 * @property acceptsPhone whether people can be found on the service by phone number
 * @property caseInsensitive whether usernames are stored lowercase
 * @property username the username / ID rule
 * @property profileLink extracts the identifier from a pasted profile link of this service (group 1), if it has one
 */
enum class MessengerService(
    val acceptsPhone: Boolean,
    val caseInsensitive: Boolean,
    val username: UsernameRule,
    val profileLink: Regex? = null
) {
    WHATSAPP(
        acceptsPhone = true,
        caseInsensitive = true,
        username = UsernameRule(
            minLength = 3,
            maxLength = 35,
            pattern = Regex("[a-z][a-z0-9._]*"),
            forbidden = listOf(
                { it.endsWith(".") },
                { it.contains("..") },
                { it.startsWith("www.") },
                { id -> WHATSAPP_DOMAIN_ENDINGS.any { id.endsWith(it) } }
            )
        ),
        profileLink = link("wa\\.me/\\+?([0-9]+)")
    ),
    TELEGRAM(
        acceptsPhone = true,
        caseInsensitive = true,
        username = UsernameRule(minLength = 4, maxLength = 32, pattern = Regex("[a-z][a-z0-9_]*")),
        profileLink = link("t\\.me/([A-Za-z0-9_]+)")
    ),
    WECHAT(
        acceptsPhone = true,
        caseInsensitive = false,
        username = UsernameRule(minLength = 6, maxLength = 20, pattern = Regex("[A-Za-z_][A-Za-z0-9_-]*"))
    ),
    FACEBOOK(
        acceptsPhone = false,
        caseInsensitive = true,
        // A username (needs a letter, no '.' at either end) or a numeric profile ID.
        username = UsernameRule(
            minLength = 1,
            maxLength = 50,
            pattern = Regex("[0-9]+|[a-z0-9][a-z0-9.]*[a-z0-9]"),
            forbidden = listOf(
                { id -> id.any { it in 'a'..'z' } && id.length < FACEBOOK_MIN_USERNAME },
                { id -> id.none { it in 'a'..'z' } && !id.all { it in '0'..'9' } }
            )
        ),
        profileLink = link("m\\.me/([A-Za-z0-9.]+)")
    ),
    SNAPCHAT(
        acceptsPhone = false,
        caseInsensitive = true,
        username = UsernameRule(minLength = 3, maxLength = 15, pattern = Regex("[a-z][a-z0-9._-]*[a-z0-9]")),
        profileLink = link("snapchat\\.com/add/([A-Za-z0-9._-]+)")
    ),
    ZALO(
        acceptsPhone = true,
        caseInsensitive = false,
        username = UsernameRule(minLength = 6, maxLength = 20, pattern = Regex("[A-Za-z0-9._]+"))
    ),
    LINE(
        acceptsPhone = true,
        caseInsensitive = true,
        username = UsernameRule(minLength = 1, maxLength = 64, pattern = Regex("[a-z0-9._-]+")),
        profileLink = link("line\\.me/ti/p/~([A-Za-z0-9._-]+)")
    ),
    KAKAOTALK(
        acceptsPhone = true,
        caseInsensitive = true,
        username = UsernameRule(minLength = 4, maxLength = 20, pattern = Regex("[a-z0-9._-]+"))
    ),
    VIBER(
        acceptsPhone = true,
        caseInsensitive = false,
        username = UsernameRule(minLength = 1, maxLength = 64, pattern = Regex("\\S+"))
    ),
    DISCORD(
        acceptsPhone = false,
        caseInsensitive = true,
        username = UsernameRule(
            minLength = 2,
            maxLength = 32,
            pattern = Regex("[a-z0-9_.]+"),
            forbidden = listOf(
                { it.contains("..") },
                { it.contains("discord") },
                { it == "everyone" || it == "here" }
            )
        )
    ),
    SLACK(
        acceptsPhone = false,
        caseInsensitive = false,
        // The member ID; the workspace is validated with [SLACK_WORKSPACE].
        username = UsernameRule(minLength = 2, maxLength = 32, pattern = Regex("[UW][A-Z0-9]+")),
        profileLink = link("([a-z0-9-]+)\\.slack\\.com/team/([UW][A-Z0-9]+)")
    ),
    GENERAL(
        acceptsPhone = true,
        caseInsensitive = false,
        username = UsernameRule(minLength = 1, maxLength = 64, pattern = Regex("[^\\r\\n]+"))
    )
    ;

    companion object {
        /** Subdomain of `<workspace>.slack.com`. */
        val SLACK_WORKSPACE = UsernameRule(minLength = 1, maxLength = 63, pattern = Regex("[a-z0-9-]+"))

        /** Messenger name of `MSG_GENERAL`. */
        const val GENERAL_NAME_MAX_LENGTH = 50
    }
}

private const val FACEBOOK_MIN_USERNAME = 5

// Domain-like endings WhatsApp rejects; only the ones the sources name, so the check is never stricter than WhatsApp.
private val WHATSAPP_DOMAIN_ENDINGS = listOf(".com", ".net", ".in")

private fun link(path: String) = Regex("(?:https?://)?(?:www\\.)?$path/?", RegexOption.IGNORE_CASE)
