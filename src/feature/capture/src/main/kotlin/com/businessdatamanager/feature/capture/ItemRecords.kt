package com.businessdatamanager.feature.capture

import android.database.SQLException
import com.businessdatamanager.core.forms.MediaStaging
import com.businessdatamanager.core.forms.apply
import com.businessdatamanager.core.forms.forget
import com.businessdatamanager.core.forms.storedIds
import com.businessdatamanager.core.media.RecordAttachments
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.ui.form.FormReader
import java.time.Clock
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.flow.first

/** The item's links to categories and contacts. */
internal class ItemLinks(val categories: ItemCategoryLinks, val contacts: ItemContactLinks)

/** An existing item as the form opens it: its saved values, and the form state to show (`null` when restored). */
internal class OpenedItem(val values: RecordValues, val state: CaptureUiState?)

/**
 * Reading and writing the item of the form with its photos and clips (`claude/features/capture.md`, *Item form*):
 * opening an existing item with an earlier draft, saving with the staged photo and clip changes, and forgetting what a
 * discard throws away.
 */
internal class ItemRecords(
    private val records: RecordStore,
    private val attachments: RecordAttachments,
    private val links: ItemLinks,
    private val drafts: DraftKeeper,
    private val clock: Clock
) {
    /**
     * The edited item and, unless [restored] after process death, the form state of its saved values with an earlier
     * draft to offer; `null` when the item does not exist.
     */
    suspend fun open(id: String, reader: FormReader, locale: Locale, restored: Boolean): OpenedItem? {
        val record = records.load(RecordId(id)) ?: return null
        return OpenedItem(record.values, if (restored) null else formState(record, reader, locale))
    }

    /**
     * Saves the record of [form] with [values] and its categories; for an existing item (a staging set) also deletes
     * the removed photos and clips and stores the arranged order. @return the staging after the save, `null` for a new
     * item
     */
    suspend fun write(form: CaptureUiState, values: RecordValues): MediaStaging? {
        val now = Instant.now(clock)
        val recordId = form.recordId
        val staging = form.staging
        if (staging == null) {
            records.save(Record(RecordId(recordId), values, now, now))
            saveLinks(form)
            return null
        }
        val existing = records.load(RecordId(recordId)) ?: throw SQLException("item no longer exists")
        records.save(existing.copy(values = values, updatedAt = now))
        saveLinks(form)
        return attachments.apply(recordId, staging)
    }

    /**
     * The draft first, then the photos and clips that would be lost: all of a new item ([staging] `null`), the added
     * ones of an existing item. A crash in between leaves only attachments the orphan sweep removes.
     */
    suspend fun forget(recordId: String, staging: MediaStaging?) {
        drafts.delete(recordId) { attachments.forget(recordId, staging) }
    }

    private suspend fun formState(record: Record, reader: FormReader, locale: Locale): CaptureUiState {
        val id = record.id.value
        val stored = attachments.storedIds(id)
        val draft = drafts.content(id, locale)
        val original = draft?.staging?.original ?: stored
        return CaptureUiState(
            inputs = reader.emptyInputs() + reader.inputsOf(record.values, locale),
            recordId = id,
            // Photos and clips the draft added stay hidden unless the draft is continued.
            staging = MediaStaging(original = original, removed = stored - original),
            resumable = draft?.let { ResumableDraft(id, it.updatedAt) },
            categories = links.categories.categoriesOf(id),
            contacts = links.contacts.contactsOf(id)
        )
    }

    private suspend fun saveLinks(form: CaptureUiState) {
        links.categories.set(form.recordId, form.categories)
        links.contacts.set(form.recordId, form.contacts)
    }
}
