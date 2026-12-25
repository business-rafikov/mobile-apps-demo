package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.TaskContactEntity
import com.businessdatamanager.core.data.db.TaskEntity
import com.businessdatamanager.core.data.db.TaskItemEntity
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * The common task tracker (`claude/data/common-db.md`, `tasks`). Deleting a task also deletes its photos, audio clips,
 * links ([TaskLinkService]) and draft. Tasks are deleted by retention only when "Delete expired tasks" is on
 * (`claude/data/data-lifecycle.md`).
 */
@Suppress("TooManyFunctions") // One function per operation on tasks, all with the same attachments.
class TaskService internal constructor(
    private val source: CommonDatabaseSource,
    private val photos: PhotoService,
    private val audio: AudioService,
    private val drafts: DraftService,
    private val clock: Clock
) {
    /** @param id the ID for the new task; its photos and clips may already be saved under it (save order) */
    suspend fun create(input: TaskInput, id: String = Validation.newId()): Task {
        Validation.requireUuid(id, "id")
        val now = clock.instant()
        val entity = entity(id, input, createdAt = now, updatedAt = now)
        source.database().tasks().insert(entity)
        drafts.delete(Owner.task(id))
        return entity.toModel()
    }

    suspend fun update(id: String, input: TaskInput): Task {
        val dao = source.database().tasks()
        val current = requireNotNull(dao.byId(id)) { "unknown task" }
        val entity = entity(id, input, createdAt = current.createdAt, updatedAt = clock.instant())
        dao.update(entity)
        drafts.delete(Owner.task(id))
        return entity.toModel()
    }

    suspend fun get(id: String): Task? = source.database().tasks().byId(id)?.toModel()

    /** The earliest deadline first, then the tasks without a deadline, newest first. */
    fun observeAll(): Flow<List<Task>> = flow {
        source.database().tasks().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    suspend fun delete(id: String) = delete(setOf(id))

    /**
     * Retention with "Delete expired tasks" on: deletes tasks created before [cutoff] with their attachments.
     *
     * @return the deleted task IDs
     */
    suspend fun deleteCreatedBefore(cutoff: Instant): Set<String> =
        source.database().tasks().idsCreatedBefore(cutoff).toSet().also { delete(it) }

    /** How many tasks [deleteCreatedBefore] would delete now. */
    suspend fun countCreatedBefore(cutoff: Instant): Int = source.database().tasks().countCreatedBefore(cutoff)

    suspend fun deleteAll() = delete(source.database().tasks().allIds().toSet())

    internal suspend fun existingIds(candidates: Set<String>): Set<String> =
        source.database().tasks().existingIds(candidates.toList()).toSet()

    // The task rows first, then their attachments and drafts (claude/main/branches.md, save and delete order).
    private suspend fun delete(ids: Set<String>) {
        val dao = source.database().tasks()
        ids.forEach { dao.delete(it) }
        photos.deleteForOwners(OwnerTable.TASKS, ids)
        audio.deleteForOwners(OwnerTable.TASKS, ids)
        drafts.deleteForOwners(OwnerTable.TASKS, ids)
    }

    private suspend fun entity(id: String, input: TaskInput, createdAt: Instant, updatedAt: Instant): TaskEntity {
        val description = Validation.text(input.description, Validation.MAX_TASK_DESCRIPTION, "description")
        require(description.none { it == '\n' || it == '\r' }) { "description must be a single line" }
        input.assigneeId?.let {
            require(source.database().contacts().byId(it) != null) { "unknown assignee" }
        }
        val cost = input.cost?.let { amount ->
            require(amount.signum() >= 0) { "cost must not be negative" }
            amount.toPlainString().also { Validation.requireLength(it, Validation.MAX_DECIMAL, "cost") }
        }
        return TaskEntity(
            id = id,
            description = description,
            details = Validation.optionalText(input.details, Validation.MAX_LONG_TEXT, "details"),
            severity = input.severity.key,
            type = input.type.key,
            assigneeId = input.assigneeId,
            createdAt = createdAt,
            deadlineAt = input.deadlineAt,
            cost = cost,
            isDone = input.isDone,
            updatedAt = updatedAt
        )
    }

    private fun TaskEntity.toModel() = Task(
        id = id,
        description = description,
        details = details,
        severity = TaskSeverity.fromKey(severity),
        type = TaskType.fromKey(type),
        assigneeId = assigneeId,
        createdAt = createdAt,
        deadlineAt = deadlineAt,
        cost = cost?.let { runCatching { BigDecimal(it) }.getOrNull() },
        updatedAt = updatedAt,
        isDone = isDone
    )
}

/**
 * The links of tasks (`claude/data/common-db.md`, `task_contacts`, `task_items`): the contacts involved in a task
 * besides its assignee, and the domain items it concerns. Deleting a task or contact removes its links.
 */
class TaskLinkService internal constructor(private val source: CommonDatabaseSource) {
    suspend fun contactsOf(taskId: String): Set<String> = source.database().taskContacts().contactIds(taskId).toSet()

    suspend fun itemsOf(taskId: String): Set<String> = source.database().taskItems().itemIds(taskId).toSet()

    /** Set in the location's form (`LocationLinkService.setTasks`). */
    suspend fun locationsOf(taskId: String): Set<String> = source.database().taskLocations().locationIds(taskId).toSet()

    /** Replaces the task's related contacts in one transaction; contacts deleted meanwhile are left out. */
    suspend fun setContacts(taskId: String, contactIds: Set<String>) {
        val contacts = source.database().contacts()
        val existing = contactIds.filter { contacts.byId(it) != null }
        source.database().taskContacts().replace(taskId, existing.map { TaskContactEntity(taskId, it) })
    }

    /** Replaces the task's related items in one transaction; the caller leaves out items the domain no longer has. */
    suspend fun setItems(taskId: String, itemIds: Set<String>) {
        itemIds.forEach { Validation.requireUuid(it, "item id") }
        source.database().taskItems().replace(taskId, itemIds.map { TaskItemEntity(taskId, it) })
    }

    /** After the domain deleted items (`claude/main/branches.md`); the tasks are kept. */
    suspend fun deleteForItems(itemIds: Set<String>) {
        val dao = source.database().taskItems()
        itemIds.forEach { dao.deleteForItem(it) }
    }

    suspend fun deleteAllItemLinks() = source.database().taskItems().deleteAll()

    internal suspend fun itemIds(): Set<String> = source.database().taskItems().allItemIds().toSet()
}
