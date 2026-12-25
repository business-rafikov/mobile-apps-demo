package com.businessdatamanager.core.testing

import android.database.SQLException
import com.businessdatamanager.core.forms.RecordDrafts
import com.businessdatamanager.core.forms.StoredDraft
import java.time.Instant

/** Drafts in memory, all written at [time]; [failing] makes deletes fail, [unreadable] reads. */
class FakeDrafts : RecordDrafts {
    val stored = linkedMapOf<String, StoredDraft>()
    var time: Instant = Instant.parse("2026-10-05T08:00:00Z")

    var failing = false
    var unreadable = false

    override suspend fun newest(exceptRecordId: String) =
        read().values.filter { it.isNew && it.recordId != exceptRecordId }.maxByOrNull { it.updatedAt }

    override suspend fun load(recordId: String) = read()[recordId]

    override suspend fun save(recordId: String, valuesJson: String, isNew: Boolean) {
        stored[recordId] = StoredDraft(recordId, valuesJson, time, isNew)
    }

    override suspend fun delete(recordId: String) {
        if (failing) throw SQLException("disk full")
        stored.remove(recordId)
    }

    private fun read(): Map<String, StoredDraft> = if (unreadable) throw SQLException("disk I/O error") else stored
}
