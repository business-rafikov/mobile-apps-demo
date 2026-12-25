package com.businessdatamanager.core.forms

import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.model.field.RecordValues

/** An existing record as its form opens it: its title, field values and named lists. */
class OpenedRecord(val title: String, val values: RecordValues, val lists: Map<String, List<String>>)

/** What goes with a deleted record, for the confirmation. */
data class RecordDeletion(val photos: Int = 0, val clips: Int = 0, val links: Int = 0)

/**
 * The records of a common table as [RecordFormViewModel] edits them, e.g. tasks. Named lists hold what is not a
 * generated form field: IDs of related records, or other text the form encodes.
 */
interface RecordFormStore {
    /** The table that owns the record's photos, clips and draft. */
    val table: OwnerTable

    suspend fun load(id: String): OpenedRecord?

    /** Creates ([isNew]) or updates the record with its links; deleted related records are left out. */
    suspend fun save(id: String, isNew: Boolean, values: RecordValues, lists: Map<String, List<String>>)

    suspend fun deletion(id: String): RecordDeletion

    /** Deletes the record with its photos, clips, links and draft. */
    suspend fun delete(id: String)
}
