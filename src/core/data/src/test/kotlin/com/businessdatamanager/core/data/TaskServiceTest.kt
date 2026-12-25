package com.businessdatamanager.core.data

import java.math.BigDecimal
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TaskServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos() }
    private val audio by lazy { data.audio() }
    private val tasks by lazy { data.tasks(photos, audio) }

    private fun source() = folder.newFile().withContent(byteArrayOf(1))

    @After
    fun tearDown() = data.close()

    @Test
    fun storesAllColumns() = runBlocking {
        val contact = data.contacts.create(ContactInput("Ann"))
        val deadline = Instant.parse("2026-12-31T17:00:00Z")
        val input = TaskInput(
            description = "Replace the pump",
            details = "Line 1\nLine 2",
            severity = TaskSeverity.CRITICAL,
            type = TaskType.ISSUE,
            assigneeId = contact.id,
            deadlineAt = deadline,
            cost = BigDecimal("1234.50"),
            isDone = true
        )
        val task = tasks.create(input)

        val loaded = tasks.get(task.id)!!
        assertEquals(input.description, loaded.description)
        assertEquals(input.details, loaded.details)
        assertEquals(TaskSeverity.CRITICAL, loaded.severity)
        assertEquals(TaskType.ISSUE, loaded.type)
        assertEquals(contact.id, loaded.assigneeId)
        assertEquals(deadline, loaded.deadlineAt)
        // Exact decimal text, scale kept.
        assertEquals(BigDecimal("1234.50"), loaded.cost)
        assertTrue(loaded.isDone)
    }

    @Test
    fun defaultsAndUnknownKeys() = runBlocking {
        val task = tasks.create(TaskInput("Check"))
        assertEquals(TaskSeverity.STANDARD, task.severity)
        assertEquals(TaskType.TASK, task.type)
        assertFalse(task.isDone)
        assertEquals(TaskSeverity.STANDARD, TaskSeverity.fromKey("urgent"))
        assertEquals(TaskType.TASK, TaskType.fromKey("bug"))
    }

    @Test
    fun rejectsInvalidInput() = runBlocking {
        fun invalid(input: TaskInput) = try {
            runBlocking { tasks.create(input) }
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue(invalid(TaskInput("")))
        assertTrue(invalid(TaskInput("two\nlines")))
        assertTrue(invalid(TaskInput("x".repeat(201))))
        assertTrue(invalid(TaskInput("Pay", cost = BigDecimal("-1"))))
        assertTrue(invalid(TaskInput("Call", assigneeId = Validation.newId())))
    }

    @Test
    fun taskLimitsApplyToAttachments() = runBlocking {
        val task = Owner.task(tasks.create(TaskInput("Photos")).id)
        repeat(TaskLimits.PHOTOS.maxCount) { photos.add(task, source(), PhotoMimeType.JPEG) }
        try {
            photos.add(task, source(), PhotoMimeType.JPEG)
            fail("expected AttachmentLimitException")
        } catch (_: AttachmentLimitException) {
            // Expected.
        }
        try {
            audio.add(task, source(), 2.minutes + 1.seconds)
            fail("expected AudioNotAllowedException")
        } catch (_: AudioNotAllowedException) {
            // Expected.
        }
    }

    @Test
    fun deleteRemovesAttachmentsAndDraft() = runBlocking {
        val task = tasks.create(TaskInput("Old"))
        val owner = Owner.task(task.id)
        photos.add(owner, source(), PhotoMimeType.JPEG)
        audio.add(owner, source(), 1.seconds)
        data.drafts.save(owner, isNew = false, valuesJson = "{}")

        tasks.delete(task.id)

        assertNull(tasks.get(task.id))
        assertEquals(0, photos.list(owner).size + audio.list(owner).size)
        assertNull(data.drafts.load(owner))
    }

    @Test
    fun listsTheEarliestDeadlineFirstAndTasksWithoutOneLast() = runBlocking {
        val day = Instant.parse("2026-12-31T17:00:00Z")
        tasks.create(TaskInput("No deadline"))
        tasks.create(TaskInput("Later", deadlineAt = day.plusSeconds(1)))
        tasks.create(TaskInput("Sooner", deadlineAt = day))

        assertEquals(listOf("Sooner", "Later", "No deadline"), tasks.observeAll().first().map { it.description })
    }

    @Test
    fun linksContactsAndItemsAndRemovesThemWithTheirEnds() = runBlocking {
        val ann = data.contacts.create(ContactInput("Ann"))
        val bob = data.contacts.create(ContactInput("Bob"))
        val task = tasks.create(TaskInput("Visit", assigneeId = ann.id))
        val item = Validation.newId()
        data.taskLinks.setContacts(task.id, setOf(ann.id, bob.id, Validation.newId()))
        data.taskLinks.setItems(task.id, setOf(item))

        // An unknown contact is left out; the assignee may also be a related contact.
        assertEquals(setOf(ann.id, bob.id), data.taskLinks.contactsOf(task.id))
        assertEquals(ContactDeletionImpact(1, relatedTasks = 1, relatedItems = 0), data.contacts.deletionImpact(ann.id))

        data.contacts.delete(ann.id)
        assertEquals(setOf(bob.id), data.taskLinks.contactsOf(task.id))
        assertNull(tasks.get(task.id)!!.assigneeId)

        tasks.delete(task.id)
        assertEquals(emptySet<String>(), data.taskLinks.contactsOf(task.id) + data.taskLinks.itemsOf(task.id))
        assertEquals(emptySet<String>(), data.taskLinks.itemIds())
    }

    @Test
    fun deleteCreatedBeforeRemovesOnlyOldTasks() = runBlocking {
        val task = tasks.create(TaskInput("Now"))

        assertEquals(emptySet<String>(), tasks.deleteCreatedBefore(task.createdAt))
        assertEquals(setOf(task.id), tasks.deleteCreatedBefore(task.createdAt.plusSeconds(1)))
        assertFalse(tasks.get(task.id) != null)
    }
}
