package com.businessdatamanager.feature.settings.history

import com.businessdatamanager.core.data.ExportLogEntry
import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.data.SharingLogEntry
import com.businessdatamanager.core.model.export.ExportFormat
import java.time.Instant

/**
 * One file that left the app.
 *
 * @property format what was exported; `null` when the export entry is gone or the file is no export
 * @property records the number of exported records, known together with [format]
 * @property targetPackage the receiving app when known
 * @property sizeBytes `null` when only the export was logged
 */
internal data class HistoryEntry(
    val id: String,
    val at: Instant,
    val kind: SharedItemKind,
    val target: ShareTarget,
    val isEncrypted: Boolean,
    val format: ExportFormat? = null,
    val records: Int? = null,
    val targetPackage: String? = null,
    val sizeBytes: Long? = null
)

/**
 * The export and sharing logs as one list, newest first (`claude/features/sharing.md`, *History page*): one entry per
 * hand-over, which already covers its export; an export without any hand-over entry stands for itself.
 */
internal fun fileHistory(exports: List<ExportLogEntry>, shares: List<SharingLogEntry>): List<HistoryEntry> {
    val exportById = exports.associateBy { it.id }
    val handedOver = shares.mapNotNullTo(mutableSetOf()) { it.exportId }
    val sent = shares.map { share ->
        val export = share.exportId?.let(exportById::get)
        HistoryEntry(
            id = share.id,
            at = share.sharedAt,
            kind = share.itemKind,
            target = share.target,
            isEncrypted = share.isEncrypted,
            format = export?.format,
            records = export?.recordCount,
            targetPackage = share.targetPackage,
            sizeBytes = share.sizeBytes
        )
    }
    val exportedOnly = exports.filter { it.id !in handedOver }.map { export ->
        HistoryEntry(
            id = export.id,
            at = export.exportedAt,
            kind = SharedItemKind.EXPORT,
            target = export.target,
            isEncrypted = export.isEncrypted,
            format = export.format,
            records = export.recordCount
        )
    }
    return (sent + exportedOnly).sortedByDescending { it.at }
}
