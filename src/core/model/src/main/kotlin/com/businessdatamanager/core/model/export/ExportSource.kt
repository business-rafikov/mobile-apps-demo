package com.businessdatamanager.core.model.export

import kotlinx.coroutines.flow.Flow

/**
 * The domain-neutral export source (`claude/features/export.md`, *Module boundary*). Implemented by the active domain,
 * usually with [ProfileExportSource]; `:core:export` never reads domain data itself.
 */
interface ExportSource {
    fun columns(format: ExportFormat): List<ExportColumn>

    /** Streams the rows; never builds the whole export in memory (`claude/main/robustness.md`). */
    fun rows(selection: RecordSelection, format: ExportFormat): Flow<ExportRow>

    /** Summary values calculated by the domain over the selection. */
    suspend fun summary(selection: RecordSelection, format: ExportFormat): List<SummaryRow>
}
