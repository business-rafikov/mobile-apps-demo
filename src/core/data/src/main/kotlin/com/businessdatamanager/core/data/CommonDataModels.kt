package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.field.messenger.MessengerService
import java.math.BigDecimal
import java.time.Instant
import kotlin.time.Duration.Companion.minutes

/**
 * A contact (`claude/data/common-db.md`, `contacts`): personal data, never logged.
 *
 * @property phone E.164 phone number
 * @property messengers at most one contact per messaging service, normalized like the `MSG_*` field types
 * @property deviceContactKey the phone contact it was copied from (`claude/data/common-db.md`, *Copy from phone
 *   contacts*); `null` = entered in the app
 */
data class Contact(
    val id: String,
    val name: String,
    val phone: String?,
    val messengers: Map<MessengerService, MessengerContact>,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deviceContactKey: String? = null
)

/** What a contact form saves; the service sets the ID and times. */
data class ContactInput(
    val name: String,
    val phone: String? = null,
    val messengers: Map<MessengerService, MessengerContact> = emptyMap(),
    val deviceContactKey: String? = null
)

/** Length limits of common user text that forms check before saving (`claude/data/common-db.md`). */
object CommonLimits {
    /** Names of contacts, groups, categories and locations. */
    const val NAME = Validation.MAX_NAME

    /** `tasks.description`. */
    const val TASK_DESCRIPTION = Validation.MAX_TASK_DESCRIPTION

    /** `tasks.details`. */
    const val LONG_TEXT = Validation.MAX_LONG_TEXT

    /** `contacts.device_contact_key`; a longer key is not stored (*Copy from phone contacts*). */
    const val DEVICE_CONTACT_KEY = Validation.MAX_DEVICE_CONTACT_KEY
}

/** What deleting a contact would affect (`claude/data/common-db.md`, `contacts`, *Delete*). */
data class ContactDeletionImpact(val assignedTasks: Int, val relatedTasks: Int, val relatedItems: Int) {
    val inUse: Boolean get() = assignedTasks > 0 || relatedTasks > 0 || relatedItems > 0
}

/**
 * The fixed types of contact groups (`claude/data/common-db.md`, `groups`): business logic finds groups by type, never
 * by name. In the order the default groups are created.
 */
enum class GroupType(val key: String) {
    SELLERS("sellers"),
    BUYERS("buyers"),
    CONTRACTORS("contractors"),
    WORKERS("workers"),
    MANAGERS("managers"),
    DEBTORS("debtors"),
    CREDITORS("creditors"),
    CUSTOMERS("customers"),
    CLIENTS("clients"),
    SERVICE_PROVIDERS("serviceproviders"),
    VENDORS("vendors"),
    OTHERS("others");

    companion object {
        fun fromKey(key: String): GroupType = entries.firstOrNull { it.key == key } ?: OTHERS
    }
}

/** A group of contacts (`claude/data/common-db.md`, `groups`); [name] is user content. */
data class Group(val id: String, val name: String, val type: GroupType)

/**
 * The names of the default groups in the app language when `common.db` is created (`claude/data/common-db.md`,
 * `groups`, *Default groups*); implemented where the localized labels are.
 */
fun interface DefaultGroupNames {
    fun name(type: GroupType): String
}

/** `tasks.severity` (`claude/data/common-db.md`). */
enum class TaskSeverity(val key: String) {
    STANDARD("standard"),
    IMPORTANT("important"),
    CRITICAL("critical");

    companion object {
        fun fromKey(key: String): TaskSeverity = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

/** `tasks.type` (`claude/data/common-db.md`). */
enum class TaskType(val key: String) {
    TASK("task"),
    ISSUE("issue");

    companion object {
        fun fromKey(key: String): TaskType = entries.firstOrNull { it.key == key } ?: TASK
    }
}

/**
 * A task of the common task tracker (`claude/data/common-db.md`, `tasks`).
 *
 * @property cost financial cost in the app currency (claude/data/common-db.md)
 */
data class Task(
    val id: String,
    val description: String,
    val details: String?,
    val severity: TaskSeverity,
    val type: TaskType,
    val assigneeId: String?,
    val createdAt: Instant,
    val deadlineAt: Instant?,
    val cost: BigDecimal?,
    val updatedAt: Instant,
    val isDone: Boolean = false
)

/** What a task form saves; the service sets the times. */
data class TaskInput(
    val description: String,
    val details: String? = null,
    val severity: TaskSeverity = TaskSeverity.STANDARD,
    val type: TaskType = TaskType.TASK,
    val assigneeId: String? = null,
    val deadlineAt: Instant? = null,
    val cost: BigDecimal? = null,
    val isDone: Boolean = false
)

/** Photo and audio limits of every task (`claude/data/common-db.md`, `tasks`). */
object TaskLimits {
    val PHOTOS = PhotoPolicy(minCount = 0, maxCount = 10)
    val AUDIO = AudioPolicy(minCount = 0, maxCount = 3, maxClipDuration = 2.minutes)
}

/** A place (`claude/data/common-db.md`, `locations`); [name] is user content. */
data class Location(val id: String, val name: String, val createdAt: Instant, val updatedAt: Instant)

/**
 * One reading of the device's position (`claude/data/common-db.md`, `location_coordinates`): personal data, never
 * logged. Degrees are exact decimals with [FRACTION_DIGITS] fraction digits.
 *
 * @property accuracyMeters the radius the device reported around the point, at least 1
 */
data class Coordinates(
    val latitude: BigDecimal,
    val longitude: BigDecimal,
    val accuracyMeters: Int,
    val takenAt: Instant,
    val id: String = Validation.newId()
) {
    companion object {
        const val FRACTION_DIGITS = 6
        val MAX_LATITUDE: BigDecimal = BigDecimal(90)
        val MAX_LONGITUDE: BigDecimal = BigDecimal(180)
    }
}

/** What a location form saves; the service sets the times. */
data class LocationInput(val name: String, val coordinates: List<Coordinates> = emptyList())

/** Limits of every location (`claude/data/common-db.md`, `locations`). */
object LocationLimits {
    val PHOTOS = PhotoPolicy(minCount = 0, maxCount = 10)
    const val COORDINATES = 10
}

/** A category; [parentId] `null` = top level. At most two levels (`claude/data/common-db.md`, `categories`). */
data class Category(val id: String, val parentId: String?, val name: String)

/** What deleting a category would also remove; the UI asks for confirmation when [linkedItems] > 0. */
data class CategoryDeletionImpact(val subcategories: Int, val linkedItems: Int)

/** Unsaved form input (`claude/data/common-db.md`, `drafts`). [valuesJson] is encoded by the form layer. */
data class Draft(val owner: Owner, val isNew: Boolean, val valuesJson: String, val updatedAt: Instant)

/** The category tree would get more than two levels. */
class CategoryDepthException : IllegalArgumentException()
