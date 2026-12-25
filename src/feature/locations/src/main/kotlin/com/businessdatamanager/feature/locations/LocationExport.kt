package com.businessdatamanager.feature.locations

import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.ListExportSource
import com.businessdatamanager.core.model.export.ListExportSource.Companion.column
import com.businessdatamanager.core.model.export.ListExportSource.Companion.names
import com.businessdatamanager.core.model.export.ListExportSource.Companion.text
import com.businessdatamanager.core.model.export.ListExportSource.Companion.time
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.feature.locations.navigation.LocationTitles
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** Hands the listed locations to the export screen (`claude/features/export.md`, *Columns of the common sections*). */
internal class LocationExport @Inject constructor(
    private val controller: ExportController,
    private val store: LocationStore
) {
    fun prepare(titles: LocationTitles, locations: List<Location>) = controller.prepare(
        ExportRequest(
            title = titles.locations,
            source = source(titles, locations),
            selection = RecordSelection.All,
            count = locations.size,
            attachments = OwnerTable.LOCATIONS
        )
    )

    private fun source(titles: LocationTitles, locations: List<Location>) = ListExportSource(
        columns = listOf(
            column("name", R.string.categories_name_label),
            column("latitude", R.string.locations_latitude, CellType.Number(null)),
            column("longitude", R.string.locations_longitude, CellType.Number(null)),
            column("accuracy_m", R.string.locations_accuracy_meters, CellType.Number(0)),
            column("measured", R.string.locations_measured, CellType.DateTime),
            column("contacts", titles.contacts),
            column("categories", titles.categories),
            column("created", R.string.export_file_created, CellType.DateTime)
        ),
        rows = flow {
            val contacts = store.contacts().first().associate { it.id to it.name }
            val categories = store.categories().first().associate { it.id to it.name }
            locations.forEach { location ->
                val related = store.related(location.id)
                val position = related.latest
                val cells = listOf(
                    text(location.name),
                    number(position?.latitude),
                    number(position?.longitude),
                    number(position?.accuracyMeters?.toBigDecimal()),
                    time(position?.takenAt),
                    names(related.contactIds.mapNotNull(contacts::get)),
                    names(related.categoryIds.mapNotNull(categories::get)),
                    time(location.createdAt)
                )
                emit(ExportRow(RecordId(location.id), cells))
            }
        }
    )

    private fun number(value: BigDecimal?): ExportCell = value?.let(ExportCell::Number) ?: ExportCell.Empty
}
