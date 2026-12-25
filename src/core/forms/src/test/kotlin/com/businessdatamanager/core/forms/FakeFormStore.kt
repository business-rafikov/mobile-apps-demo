package com.businessdatamanager.core.forms

import android.database.SQLException
import android.database.sqlite.SQLiteFullException
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.testing.FakeAttachments

/** Records in memory; [failing] makes saves and deletes fail. */
internal class FakeFormStore(private val attachments: FakeAttachments) : RecordFormStore {
    override val table = OwnerTable.TASKS
    val records = mutableMapOf<String, OpenedRecord>()
    var failing = false
    var isFull = false

    override suspend fun load(id: String) = records[id]

    override suspend fun save(id: String, isNew: Boolean, values: RecordValues, lists: Map<String, List<String>>) {
        if (isFull) throw SQLiteFullException()
        if (failing) throw SQLException("disk full")
        records[id] = OpenedRecord("saved", values, lists)
    }

    override suspend fun deletion(id: String) = RecordDeletion(photos = attachments.photos.value[id].orEmpty().size)

    override suspend fun delete(id: String) {
        if (failing) throw SQLException("disk full")
        records.remove(id)
        attachments.deleteAll(id)
    }
}
