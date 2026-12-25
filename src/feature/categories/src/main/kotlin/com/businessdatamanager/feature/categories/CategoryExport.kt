package com.businessdatamanager.feature.categories

import com.businessdatamanager.core.data.CategoryNode
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.ListExportSource
import com.businessdatamanager.core.model.export.ListExportSource.Companion.column
import com.businessdatamanager.core.model.export.ListExportSource.Companion.text
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.record.RecordId
import javax.inject.Inject
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.map

/** Hands the listed categories to the export screen (`claude/features/export.md`, *Columns of the common sections*). */
internal class CategoryExport @Inject constructor(private val controller: ExportController) {
    fun prepare(title: Int, categories: List<CategoryNode>) = controller.prepare(
        ExportRequest(
            title = title,
            source = ListExportSource(
                columns = listOf(
                    column("name", R.string.categories_name_label),
                    column("parent", R.string.categories_parent_label)
                ),
                rows = categories.asFlow().map { (category, parent) ->
                    ExportRow(RecordId(category.id), listOf(text(category.name), text(parent?.name)))
                }
            ),
            selection = RecordSelection.All,
            count = categories.size
        )
    )
}
