package com.businessdatamanager.buildlogic.config

import java.io.StringReader
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.IllformedLocaleException
import java.util.Locale
import java.util.Properties

/**
 * Merged domain properties: `domain.defaults.properties` (local, untracked; created from
 * `domain.defaults.properties.example`) overridden by `domain.properties`.
 * Rules: claude/main/branches.md → "Domain properties files"; setup: claude/dev/local-environment.md.
 */
class DomainProperties private constructor(
    val values: Map<String, String>,
    private val defaults: Map<String, String>,
    private val overrides: Map<String, String>,
) {
    val domainId: String get() = values.getValue(KEY_DOMAIN_ID)
    val applicationId: String get() = values.getValue(KEY_APPLICATION_ID)
    val domainModule: String get() = values.getValue(KEY_DOMAIN_MODULE)
    val domainRevision: Int get() = values.getValue(KEY_DOMAIN_REVISION).toInt()
    val supportedLanguages: List<String> get() = splitList(values.getValue(KEY_SUPPORTED_LANGUAGES))

    /**
     * Reasons why a release build must not be produced with this configuration. Empty when release is allowed.
     * A key counts as overridden only if `domain.properties` sets it to a value different from the default,
     * so copying the sample value into the branch does not pass the guard. Any key still at [PLACEHOLDER_VALUE]
     * also blocks the release.
     */
    fun releaseBlockers(): List<String> {
        val notOverridden = splitList(values.getValue(KEY_REQUIRED_FOR_RELEASE)).mapNotNull { key ->
            when (overrides[key]) {
                null -> "'$key' is not set in $OVERRIDES_FILE"
                defaults[key] -> "'$key' in $OVERRIDES_FILE still has the default value"
                else -> null
            }
        }
        val placeholders = values.filterValues { it == PLACEHOLDER_VALUE }.keys.sorted().map {
            "'$it' is still the placeholder '$PLACEHOLDER_VALUE'"
        }
        return notOverridden + placeholders
    }

    /**
     * Publisher details that still have the sample value of the committed template, e.g. in the legal texts. They block
     * a release too. Their real values come from the local defaults file, so they need no override, and the messages
     * name only the keys.
     */
    fun samplePublisherDetails(templateText: String): List<String> {
        val template = parseProperties(templateText)
        return PUBLISHER_KEYS.filter { it in template && values[it] == template[it] }.map {
            "'$it' still has the sample value of $TEMPLATE_FILE: set the publisher's real value in $DEFAULTS_FILE"
        }
    }

    companion object {
        const val DEFAULTS_FILE = "domain.defaults.properties"
        const val TEMPLATE_FILE = "domain.defaults.properties.example"
        const val OVERRIDES_FILE = "domain.properties"

        const val KEY_DOMAIN_ID = "domainId"
        const val KEY_APPLICATION_ID = "applicationId"
        const val KEY_DOMAIN_MODULE = "domainModule"
        const val KEY_DOMAIN_REVISION = "domainRevision"
        const val KEY_SUPPORTED_LANGUAGES = "supportedLanguages"
        const val KEY_LEGAL_COMPANY_NAME = "legalCompanyName"
        const val KEY_SUPPORT_EMAIL = "supportEmail"
        const val KEY_LEGAL_COMPANY_ADDRESS = "legalCompanyAddress"
        const val KEY_LEGAL_EFFECTIVE_DATE = "legalEffectiveDate"
        const val KEY_LEGAL_GOVERNING_LAW = "legalGoverningLaw"
        const val KEY_LEGAL_COURTS = "legalCourts"
        const val KEY_LEGAL_LIABILITY_CAP = "legalLiabilityCap"
        const val KEY_REQUIRED_FOR_RELEASE = "requiredForRelease"
        const val KEY_DEVELOPER_WHATSAPP = "developerWhatsapp"
        const val KEY_DEVELOPER_TELEGRAM = "developerTelegram"

        /** A value not decided yet: accepted by format checks of keys that allow it, but blocks release builds. */
        const val PLACEHOLDER_VALUE = "TODO"

        /** The template holds only samples of these (claude/dev/local-environment.md, *Session check*). */
        private val PUBLISHER_KEYS = listOf(
            KEY_SUPPORT_EMAIL,
            KEY_LEGAL_COMPANY_NAME,
            KEY_LEGAL_COMPANY_ADDRESS,
            KEY_LEGAL_GOVERNING_LAW,
            KEY_LEGAL_COURTS,
            KEY_LEGAL_LIABILITY_CAP,
            KEY_DEVELOPER_TELEGRAM,
        )

        /** Keys the build logic itself depends on; the defaults file must define them. */
        private val MANDATORY_KEYS = listOf(
            KEY_DOMAIN_ID,
            KEY_APPLICATION_ID,
            KEY_DOMAIN_MODULE,
            KEY_DOMAIN_REVISION,
            KEY_SUPPORTED_LANGUAGES,
            KEY_LEGAL_EFFECTIVE_DATE,
            KEY_REQUIRED_FOR_RELEASE,
            KEY_DEVELOPER_WHATSAPP,
            KEY_DEVELOPER_TELEGRAM,
        )

        /**
         * Keys that may be set to an empty value, meaning "not provided". The app hides the related UI
         * (claude/features/developer-contacts.md).
         */
        val OPTIONAL_KEYS = setOf(KEY_DEVELOPER_WHATSAPP)

        /** Keys that configure the build rather than the app; they are not exposed as `DomainProperties` constants. */
        val BUILD_ONLY_KEYS = setOf(KEY_DOMAIN_MODULE, KEY_REQUIRED_FOR_RELEASE)

        const val MAX_DOMAIN_REVISION = 999

        private val KEY_PATTERN = Regex("[a-z][A-Za-z0-9]*")
        private val DOMAIN_ID_PATTERN = Regex("[a-z0-9]{2,20}")
        private val PACKAGE_SEGMENT_PATTERN = Regex("[A-Za-z][A-Za-z0-9_]*")
        private val DOMAIN_MODULE_PATTERN = Regex(":domain:[a-z0-9_]+")

        /**
         * WhatsApp username rules, as used by `wa.me/<username>`: 3–35 lowercase letters, digits, `.` or `_`, at least
         * one letter, not starting or ending with `.`, not starting with `www.`.
         */
        private val WHATSAPP_USERNAME_PATTERN = Regex("(?!www\\.)(?=[a-z0-9._]*[a-z])[a-z0-9_][a-z0-9._]{1,33}[a-z0-9_]")

        /** Telegram username rules, as used by `t.me/<username>`. */
        private val TELEGRAM_USERNAME_PATTERN = Regex("[A-Za-z][A-Za-z0-9_]{3,30}[A-Za-z0-9]")

        /**
         * Parses and validates both files. Collects every problem before failing, so one build run reports all of them.
         *
         * @param targetLanguages the tags `supportedLanguages` may use ([TargetLanguages]); `null` skips that check
         * @throws DomainPropertiesException if the configuration is invalid.
         */
        fun parse(
            defaultsText: String,
            overridesText: String?,
            targetLanguages: Collection<String>? = null,
        ): DomainProperties {
            val defaults = parseProperties(defaultsText)
            val overrides = overridesText?.let(::parseProperties).orEmpty()
            val errors = mutableListOf<String>()

            defaults.keys.filterNot(KEY_PATTERN::matches).sorted().forEach {
                errors += "Key '$it' in $DEFAULTS_FILE must be lowerCamelCase ASCII (it becomes a Kotlin constant name)"
            }
            MANDATORY_KEYS.filterNot(defaults::containsKey).forEach {
                errors += "'$it' must be defined in $DEFAULTS_FILE"
            }
            (overrides.keys - defaults.keys).sorted().forEach {
                errors += "Unknown key '$it' in $OVERRIDES_FILE: every key must be defined in $DEFAULTS_FILE first"
            }
            if (KEY_REQUIRED_FOR_RELEASE in overrides) {
                errors += "'$KEY_REQUIRED_FOR_RELEASE' is master-owned and must not be overridden in $OVERRIDES_FILE"
            }
            if (errors.isNotEmpty()) throw DomainPropertiesException(errors)

            val merged = defaults + overrides.filterKeys(defaults::containsKey)
            (merged.filterValues(String::isBlank).keys - OPTIONAL_KEYS).sorted().forEach {
                errors += "'$it' must not be empty"
            }
            errors += validateFormats(merged, targetLanguages)
            splitList(merged.getValue(KEY_REQUIRED_FOR_RELEASE)).filterNot(defaults::containsKey).forEach {
                errors += "'$KEY_REQUIRED_FOR_RELEASE' lists '$it', which is not defined in $DEFAULTS_FILE"
            }
            if (errors.isNotEmpty()) throw DomainPropertiesException(errors)

            return DomainProperties(merged, defaults, overrides)
        }

        /**
         * Checks that the local, untracked defaults file defines exactly the keys of the committed template, and keeps
         * the template's master-owned `requiredForRelease`. Catches keys added in master but not yet copied locally.
         */
        fun checkDefaultsMatchTemplate(templateText: String, defaultsText: String): List<String> {
            val template = parseProperties(templateText)
            val defaults = parseProperties(defaultsText)
            return buildList {
                (template.keys - defaults.keys).sorted().forEach {
                    add("'$it' is missing from $DEFAULTS_FILE: copy it from $TEMPLATE_FILE and set your value")
                }
                (defaults.keys - template.keys).sorted().forEach {
                    add(
                        "'$it' in $DEFAULTS_FILE is not defined in $TEMPLATE_FILE: " +
                            "remove it, or add it to the template in master",
                    )
                }
                val required = template[KEY_REQUIRED_FOR_RELEASE]
                val local = defaults[KEY_REQUIRED_FOR_RELEASE]
                if (required != null && local != null && local != required) {
                    add(
                        "'$KEY_REQUIRED_FOR_RELEASE' in $DEFAULTS_FILE must equal the value in $TEMPLATE_FILE " +
                            "('$required')",
                    )
                }
            }
        }

        private fun validateFormats(values: Map<String, String>, targets: Collection<String>?): List<String> = buildList {
            val domainId = values.getValue(KEY_DOMAIN_ID)
            if (!DOMAIN_ID_PATTERN.matches(domainId)) {
                add("'$KEY_DOMAIN_ID' must be 2–20 lowercase ASCII letters or digits, was '$domainId'")
            }

            val applicationId = values.getValue(KEY_APPLICATION_ID)
            val segments = applicationId.split('.')
            if (segments.size < 2 || !segments.all(PACKAGE_SEGMENT_PATTERN::matches)) {
                add("'$KEY_APPLICATION_ID' must be a valid package name with at least two segments, was '$applicationId'")
            }

            val domainModule = values.getValue(KEY_DOMAIN_MODULE)
            if (!DOMAIN_MODULE_PATTERN.matches(domainModule)) {
                add("'$KEY_DOMAIN_MODULE' must be a Gradle path like ':domain:<name>', was '$domainModule'")
            }

            val revision = values.getValue(KEY_DOMAIN_REVISION)
            if (revision.toIntOrNull()?.takeIf { it in 0..MAX_DOMAIN_REVISION } == null) {
                add("'$KEY_DOMAIN_REVISION' must be an integer 0–$MAX_DOMAIN_REVISION, was '$revision'")
            }

            val languages = splitList(values.getValue(KEY_SUPPORTED_LANGUAGES))
            if ("en" !in languages) add("'$KEY_SUPPORTED_LANGUAGES' must contain 'en' (the fallback language)")
            languages.filterNot(::isWellFormedLanguageTag).forEach {
                add("'$KEY_SUPPORTED_LANGUAGES' contains '$it', which is not a well-formed BCP-47 language tag")
            }
            if (targets != null) {
                languages.filter(::isWellFormedLanguageTag).filterNot { it in targets }.forEach {
                    add("'$KEY_SUPPORTED_LANGUAGES' contains '$it', which is not in ${TargetLanguages.CATALOG_FILE}")
                }
            }

            val effectiveDate = values.getValue(KEY_LEGAL_EFFECTIVE_DATE)
            if (!isIsoDate(effectiveDate)) {
                add("'$KEY_LEGAL_EFFECTIVE_DATE' must be yyyy-MM-dd, was '$effectiveDate'")
            }

            val whatsapp = values.getValue(KEY_DEVELOPER_WHATSAPP)
            val whatsappProvided = whatsapp.isNotEmpty() && whatsapp != PLACEHOLDER_VALUE
            if (whatsappProvided && !WHATSAPP_USERNAME_PATTERN.matches(whatsapp)) {
                add(
                    "'$KEY_DEVELOPER_WHATSAPP' must be a WhatsApp username without '@': 3–35 lowercase letters, " +
                        "digits, '.' or '_', with at least one letter, not starting or ending with '.', " +
                        "not starting with 'www.', was '$whatsapp'",
                )
            }

            val telegram = values.getValue(KEY_DEVELOPER_TELEGRAM)
            if (telegram != PLACEHOLDER_VALUE && !TELEGRAM_USERNAME_PATTERN.matches(telegram)) {
                add(
                    "'$KEY_DEVELOPER_TELEGRAM' must be a Telegram username without '@': 5–32 letters, digits or " +
                        "'_', starting with a letter and not ending with '_', was '$telegram'",
                )
            }
        }

        /** Validation only: the parsed date is discarded; the value stays a string in the generated config. */
        private fun isIsoDate(value: String): Boolean =
            try {
                LocalDate.parse(value)
                true
            } catch (_: DateTimeParseException) {
                false
            }

        private fun isWellFormedLanguageTag(tag: String): Boolean =
            try {
                Locale.Builder().setLanguageTag(tag)
                true
            } catch (_: IllformedLocaleException) {
                false
            }

        internal fun parseProperties(text: String): Map<String, String> {
            val properties = Properties()
            properties.load(StringReader(text))
            return properties.stringPropertyNames().associateWith { properties.getProperty(it).trim() }
        }

        private fun splitList(value: String): List<String> =
            value.split(',').map(String::trim).filter(String::isNotEmpty)
    }
}

class DomainPropertiesException(val errors: List<String>) :
    IllegalArgumentException(
        errors.joinToString(
            separator = "\n  - ",
            prefix = "Invalid domain properties (claude/main/branches.md):\n  - ",
        ),
    )
