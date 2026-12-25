package com.businessdatamanager.feature.contacts

import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.FieldExportMapper
import com.businessdatamanager.core.model.export.ListExportSource
import com.businessdatamanager.core.model.export.ListExportSource.Companion.column
import com.businessdatamanager.core.model.export.ListExportSource.Companion.names
import com.businessdatamanager.core.model.export.ListExportSource.Companion.text
import com.businessdatamanager.core.model.export.ListExportSource.Companion.time
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.feature.contacts.contact.ContactRow
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * Hands the listed contacts or groups to the export screen (`claude/features/export.md`, *Columns of the common
 * sections*); the link to a phone contact is never exported.
 */
internal class ContactExport @Inject constructor(
    private val controller: ExportController,
    private val store: GroupStore
) {
    /** @param groupsTitle the displayed name of the Groups section */
    fun contacts(title: Int, groupsTitle: Int, rows: List<ContactRow>) = prepare(
        title = title,
        count = rows.size,
        source = ListExportSource(
            columns = ContactFields.all.flatMap(FieldExportMapper::columns) + listOf(
                column("groups", groupsTitle),
                column("created", R.string.export_file_created, CellType.DateTime)
            ),
            rows = flow {
                rows.forEach { (contact, groupNames) ->
                    val values = ContactFields.values(contact)
                    val cells = ContactFields.all.flatMap { FieldExportMapper.cells(it, values, appCurrency = null) } +
                        listOf(names(groupNames), time(contact.createdAt))
                    emit(ExportRow(RecordId(contact.id), cells))
                }
            }
        )
    )

    /** @param contactsTitle the displayed name of the Contacts section */
    fun groups(title: Int, contactsTitle: Int, groups: List<Group>) = prepare(
        title = title,
        count = groups.size,
        source = ListExportSource(
            columns = listOf(
                column("name", R.string.categories_name_label),
                column("type", R.string.contacts_group_type_label, CellType.Choice),
                column("contacts", contactsTitle)
            ),
            rows = flow {
                val memberships = store.memberships().first()
                val contacts = store.contacts().first()
                groups.forEach { group ->
                    val members = contacts.filter { group.id in memberships[it.id].orEmpty() }.map { it.name }
                    val type = ExportCell.Choice(group.type.key, TextRes(group.type.label))
                    emit(ExportRow(RecordId(group.id), listOf(text(group.name), type, names(members))))
                }
            }
        )
    )

    private fun prepare(title: Int, count: Int, source: ListExportSource) =
        controller.prepare(ExportRequest(title, source, RecordSelection.All, count))
}
