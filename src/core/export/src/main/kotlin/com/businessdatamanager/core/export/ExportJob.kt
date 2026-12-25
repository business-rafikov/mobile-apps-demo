package com.businessdatamanager.core.export

import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.progress.OperationProgress
import java.io.File

/**
 * What a section list hands to the export screen (`claude/main/ui.md`, *Section lists*). Kept only in memory: it holds
 * the user's search, which must not be stored.
 *
 * @property title the displayed name of the section, also the name of the first sheet
 * @property count the number of records in [selection]
 * @property attachments whose photos and clips can be included; `null` = the records have none
 * @property hasAudio whether the records can have audio clips
 */
class ExportRequest(
    val title: Int,
    val source: ExportSource,
    val selection: RecordSelection,
    val count: Int,
    val attachments: OwnerTable? = null,
    val hasAudio: Boolean = false
)

/**
 * One export with the user's choices.
 *
 * @property password encrypts the file; the runner clears it when the export ends
 */
class ExportJob(
    val request: ExportRequest,
    val format: ExportFormat,
    val options: ExportOptions,
    val includePhotos: Boolean = false,
    val includeAudio: Boolean = false,
    val password: CharArray? = null
)

enum class ExportPhase { PREPARING, RECORDS, ATTACHMENTS, FINISHING }

/**
 * A finished file in the share cache.
 *
 * @property options what it was created with; an email about it uses the same language and date format
 */
data class ExportedFile(
    val file: File,
    val format: ExportFormat,
    val mimeType: String,
    val recordCount: Int,
    val isEncrypted: Boolean,
    val options: ExportOptions
) {
    val size: Long = file.length()
}

sealed interface ExportState {
    data object Idle : ExportState

    /**
     * @property records how many records are written
     * @property total how many records the export has
     * @property cancelling the user cancelled; the partial file is being deleted
     */
    data class Running(
        val progress: OperationProgress<ExportPhase>,
        val records: Int = 0,
        val total: Int = 0,
        val cancelling: Boolean = false
    ) : ExportState

    data class Ready(val file: ExportedFile) : ExportState

    /** @property missingBytes how much space must be freed; `null` = the export failed for another reason */
    data class Failed(val missingBytes: Long? = null) : ExportState
}
