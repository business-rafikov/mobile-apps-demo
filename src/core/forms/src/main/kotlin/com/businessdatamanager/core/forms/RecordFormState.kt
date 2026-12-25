package com.businessdatamanager.core.forms

import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.ui.form.DraftEnvelope
import com.businessdatamanager.core.ui.form.FieldInput
import java.time.Instant

/**
 * The form of a common record, e.g. a task.
 *
 * @property recordId the ID a new record will get, or the edited record's; also the owner of its draft and attachments
 * @property lists named lists besides the fields, e.g. the related contacts
 * @property touched fields the user has left; their errors are shown
 * @property saveAttempted a save was refused because of errors: all errors are shown
 * @property staging the waiting photo and clip changes of an existing record; `null` for a new one
 * @property resumable an unsaved draft offered for resuming
 * @property missing the edited record does not exist (any more)
 * @property deletion the open delete confirmation
 */
data class RecordFormState(
    val inputs: Map<FieldId, FieldInput>,
    val recordId: String,
    val lists: Map<String, List<String>> = emptyMap(),
    val touched: Set<FieldId> = emptySet(),
    val saveAttempted: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val staging: MediaStaging? = null,
    val resumable: ResumableRecord? = null,
    val loading: Boolean = false,
    val missing: Boolean = false,
    val deletion: RecordDeletion? = null,
    val deleting: Boolean = false
) {
    val isNew: Boolean get() = staging == null

    /** Saving, or the record is not ready: Save is ignored. */
    val busy: Boolean get() = saving || loading || missing

    fun list(name: String): List<String> = lists[name].orEmpty()

    fun ids(name: String): Set<String> = list(name).toSet()
}

/** A draft offered for resuming: the record it belongs to and its last change. */
data class ResumableRecord(val recordId: String, val updatedAt: Instant)

enum class RecordFormEvent {
    /** Saved or deleted; the form closes. */
    CLOSE,
    SAVE_FAILED,

    /** Not saved: the device storage is full. */
    STORAGE_FULL,
    DELETE_FAILED
}

/** The entries of a form with its lists and, for an existing record, its staging, as one JSON text. */
internal object RecordFormJson {
    fun encode(formJson: String, lists: Map<String, List<String>>, staging: MediaStaging?): String =
        DraftEnvelope.wrap(formJson, lists.mapKeys { LIST + it.key } + staging?.toLists().orEmpty())

    /** The entries' JSON, the lists and the staging lists. */
    fun decode(json: String): Triple<String, Map<String, List<String>>, Map<String, List<String>>> {
        val (form, stored) = requireNotNull(DraftEnvelope.unwrap(json)) { "Not a form" }
        val (lists, staging) = stored.entries.partition { it.key.startsWith(LIST) }
        return Triple(
            form,
            lists.associate { it.key.removePrefix(LIST) to it.value },
            staging.associate { it.key to it.value }
        )
    }

    private const val LIST = "list."
}
