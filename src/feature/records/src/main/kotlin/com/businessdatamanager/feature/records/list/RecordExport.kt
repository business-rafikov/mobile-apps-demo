package com.businessdatamanager.feature.records.list

import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.record.RecordStore
import javax.inject.Inject

/** Hands the listed or selected items to the export screen (`claude/features/records.md`, *Export*). */
internal class RecordExport @Inject constructor(
    private val runner: ExportController,
    private val source: ExportSource,
    private val records: RecordStore,
    private val config: DomainConfig
) {
    /** @param title the displayed name of the Items section */
    suspend fun prepare(title: Int, selection: RecordSelection) {
        val count = when (selection) {
            is RecordSelection.Ids -> records.existingIds(selection.ids).size
            is RecordSelection.Filtered -> records.count(selection.query)
            RecordSelection.All -> error("The list always has a query")
        }
        runner.prepare(
            ExportRequest(
                title = title,
                source = source,
                selection = selection,
                count = count,
                attachments = OwnerTable.ITEMS,
                hasAudio = config.audioPolicy != null
            )
        )
    }
}
