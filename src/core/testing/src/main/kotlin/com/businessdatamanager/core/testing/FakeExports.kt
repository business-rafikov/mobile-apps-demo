package com.businessdatamanager.core.testing

import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportJob
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.RecordSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import org.junit.Assert.assertEquals

/** Remembers what a list hands to the export screen. */
class FakeExports : ExportController {
    override val state = MutableStateFlow<ExportState>(ExportState.Idle)
    override var request: ExportRequest? = null

    override fun prepare(request: ExportRequest) {
        this.request = request
    }

    override fun start(job: ExportJob) = Unit

    override fun cancel() = Unit

    /** The prepared rows as column key to cell, without the empty cells. */
    suspend fun rows(): List<Map<String, ExportCell>> {
        val request = requireNotNull(request)
        val columns = request.source.columns(ExportFormat.CSV)
        return request.source.rows(RecordSelection.All, ExportFormat.CSV).toList().map { row ->
            assertEquals(columns.size, row.cells.size)
            columns.map { it.key }.zip(row.cells).toMap().filterValues { it != ExportCell.Empty }
        }.also { assertEquals(request.count, it.size) }
    }
}
