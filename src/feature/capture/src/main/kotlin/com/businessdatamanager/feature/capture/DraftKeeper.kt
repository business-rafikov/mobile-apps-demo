package com.businessdatamanager.feature.capture

import android.database.SQLException
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.forms.MediaStaging
import com.businessdatamanager.core.forms.RecordDrafts
import com.businessdatamanager.core.forms.StoredDraft
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.ui.form.DraftEnvelope
import com.businessdatamanager.core.ui.form.FieldInput
import com.businessdatamanager.core.ui.form.FormDrafts
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The entries of a stored draft with the chosen categories, and for an existing item its staged media changes. */
internal data class DraftContent(
    val inputs: Map<FieldId, FieldInput>,
    val staging: MediaStaging?,
    val categories: Set<String>,
    val contacts: Set<String>,
    val updatedAt: Instant
)

/**
 * Writes, reads and deletes the item form's drafts (`claude/features/capture.md`, *Drafts*). Writes and deletes are
 * serialized, so a late autosave never brings back a deleted draft. A draft of an existing item also keeps its
 * [MediaStaging].
 */
internal class DraftKeeper(
    private val drafts: RecordDrafts,
    private val codec: FormDrafts,
    private val diagnostics: Diagnostics
) {
    private val lock = Mutex()

    /** `null` also when the drafts cannot be read now. */
    suspend fun newest(exceptRecordId: String): StoredDraft? {
        var draft: StoredDraft? = null
        diagnostics.attempt(ERROR_DRAFT_READ, CONTEXT_DRAFT) { draft = drafts.newest(exceptRecordId) }
        return draft
    }

    /** The draft of [recordId] for [locale]; `null` when there is none or it cannot be read. */
    suspend fun content(recordId: String, locale: Locale): DraftContent? {
        val draft = drafts.load(recordId) ?: return null
        return try {
            val envelope = DraftEnvelope.unwrap(draft.valuesJson)
            val lists = envelope?.second.orEmpty()
            DraftContent(
                inputs = codec.decode(envelope?.first ?: draft.valuesJson, locale),
                staging = if (draft.isNew || envelope == null) null else MediaStaging.fromLists(lists),
                categories = lists[KEY_CATEGORIES].orEmpty().toSet(),
                contacts = lists[KEY_CONTACTS].orEmpty().toSet(),
                updatedAt = draft.updatedAt
            )
        } catch (e: IllegalArgumentException) {
            // Damaged JSON (kotlinx.serialization's errors are IllegalArgumentExceptions).
            diagnostics.report(e, ERROR_DRAFT_READ, CONTEXT_DRAFT)
            null
        }
    }

    /**
     * Writes the draft of [state]'s item if [stillCurrent] holds once the lock is taken; its staging is set for an
     * existing item. A failed write keeps the entries in the form and in `SavedStateHandle`; the next change tries
     * again.
     */
    suspend fun write(state: CaptureUiState, locale: Locale, stillCurrent: () -> Boolean) {
        val staging = state.staging
        lock.withLock {
            if (!stillCurrent()) return
            try {
                val form = codec.encode(state.inputs, locale)
                val lists = staging?.toLists().orEmpty() + mapOf(
                    KEY_CATEGORIES to state.categories.toList(),
                    KEY_CONTACTS to state.contacts.toList()
                )
                val plain = staging == null && state.categories.isEmpty() && state.contacts.isEmpty()
                val json = if (plain) form else DraftEnvelope.wrap(form, lists)
                drafts.save(state.recordId, json, isNew = staging == null)
            } catch (e: SQLException) {
                diagnostics.report(e, ERROR_DRAFT, CONTEXT_DRAFT)
            } catch (e: IllegalArgumentException) {
                // Longer than the drafts table allows (claude/data/common-db.md, `drafts`).
                diagnostics.report(e, ERROR_DRAFT, CONTEXT_DRAFT)
            }
        }
    }

    /**
     * Deletes the draft, then runs [then]. A failure is only recorded: the item is saved or its entries are thrown away
     * already.
     */
    suspend fun delete(recordId: String, then: suspend () -> Unit = {}) {
        diagnostics.attempt(ERROR_DRAFT, CONTEXT_DRAFT) {
            lock.withLock { drafts.delete(recordId) }
            then()
        }
    }

    private companion object {
        const val ERROR_DRAFT = "capture.draft_failed"
        const val ERROR_DRAFT_READ = "capture.draft_unreadable"
        const val CONTEXT_DRAFT = "capture.draft"
        const val KEY_CATEGORIES = "categories"
        const val KEY_CONTACTS = "contacts"
    }
}
