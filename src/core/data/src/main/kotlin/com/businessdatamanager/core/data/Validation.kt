package com.businessdatamanager.core.data

import java.text.Normalizer
import java.util.UUID

/**
 * Checks before writing (`claude/data/common-db.md`, *Conventions*): SQLite enforces no lengths or formats
 * (`claude/data/sqlite.md`), so the services do. Longer values are rejected, never truncated.
 */
internal object Validation {
    const val UUID_LENGTH = 36
    const val MAX_DOCS_VERSION = 100
    const val MAX_LANGUAGE = 35
    const val MAX_MIME_TYPE = 127
    const val MAX_PACKAGE = 255
    const val MAX_NAME = 100
    const val MAX_DEVICE_CONTACT_KEY = 1_000
    const val MAX_TASK_DESCRIPTION = 200
    const val MAX_LONG_TEXT = 10_000
    const val MAX_DECIMAL = 64
    const val MAX_DRAFT_JSON = 1_000_000

    private val E164 = Regex("\\+[1-9][0-9]{1,14}")
    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    fun newId(): String = UUID.randomUUID().toString()

    fun requireUuid(value: String, name: String) {
        require(value.length == UUID_LENGTH && runCatching { UUID.fromString(value) }.isSuccess) {
            "$name is not a UUID"
        }
    }

    fun requireLength(value: String, max: Int, name: String) {
        require(value.isNotEmpty() && value.length <= max) { "$name must be 1..$max characters" }
    }

    /** User text in Unicode NFC (claude/main/localization.md §1), checked for 1..[max] characters. */
    fun text(value: String, max: Int, name: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFC).also { requireLength(it, max, name) }

    /** Optional user text: blank = `null`. */
    fun optionalText(value: String?, max: Int, name: String): String? =
        value?.takeIf { it.isNotBlank() }?.let { text(it, max, name) }

    fun requireE164(value: String, name: String) {
        require(E164.matches(value)) { "$name is not an E.164 number" }
    }

    fun requirePackage(value: String) {
        requireLength(value, MAX_PACKAGE, "targetPackage")
        require(PACKAGE.matches(value)) { "targetPackage is not a package name" }
    }
}
