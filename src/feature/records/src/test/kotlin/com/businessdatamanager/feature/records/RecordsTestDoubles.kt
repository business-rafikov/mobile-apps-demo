package com.businessdatamanager.feature.records

import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ItemDeleter
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.RecordDeletionImpact
import com.businessdatamanager.core.data.RelatedFilter
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.FilterDefinition
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.domain.SortOption
import com.businessdatamanager.core.model.export.ExportColumn
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.Page
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.feature.records.list.RelatedRecords
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** A domain with a title, a Yes / No filter, two sort orders and a search. Labels reuse common strings. */
internal class TestDomainConfig : DomainConfig {
    override val domainId = "test"
    override val fields = listOf(
        FieldDefinition(TITLE, TextRes(com.businessdatamanager.core.l10n.R.string.home_section_items), FieldType.TEXT),
        FieldDefinition(FLAG, TextRes(com.businessdatamanager.core.l10n.R.string.form_boolean_yes), FieldType.BOOLEAN)
    )
    override val calculations: List<Calculation> = emptyList()
    override val exportProfiles: Map<ExportFormat, ExportProfile> = emptyMap()
    override val retentionDateField: FieldId? = null
    override val photoPolicy = PhotoPolicy.NONE
    override val audioPolicy: AudioPolicy? = null
    override val listFields = listOf(TITLE, FLAG)
    override val sortOptions = listOf(
        SortOption("newest", TextRes(com.businessdatamanager.core.l10n.R.string.home_section_items), null, true),
        SortOption("title", TextRes(com.businessdatamanager.core.l10n.R.string.home_section_items), TITLE, false)
    )
    override val filters = listOf(FilterDefinition("flag", fields[1].label, FLAG))
    override val searchFields = listOf(TITLE)

    companion object {
        val TITLE = FieldId("title")
        val FLAG = FieldId("flag")
    }
}

/** Records every query it is asked for and answers with one generated record. */
internal class QueryRecordingStore : RecordStore {
    val queries = mutableListOf<RecordQuery>()
    val record = Record(
        RecordId.random(),
        mapOf(TestDomainConfig.TITLE to FieldValue.Text.of("Sample")),
        Instant.EPOCH,
        Instant.EPOCH
    )

    override suspend fun count(query: RecordQuery) = 1

    override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> {
        queries += query
        return Page(listOf(record), null)
    }

    override suspend fun load(id: RecordId) = record.takeIf { it.id == id }

    override fun observe(id: RecordId): Flow<Record?> = flowOf(record.takeIf { it.id == id })

    override fun changes(): Flow<Unit> = flowOf(Unit)

    override suspend fun existingIds(candidates: Set<RecordId>) = candidates

    override suspend fun save(record: Record) = Unit

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> = emptySet()

    override suspend fun countExpired(cutoff: Instant, zone: ZoneId): Int = 0

    override suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId> = emptySet()

    override suspend fun deleteAll() = Unit

    override val backupSchemaVersion = 1

    override suspend fun writeBackup(output: OutputStream) = Unit

    override suspend fun restoreBackup(input: InputStream, schemaVersion: Int, mode: RestoreMode) = Unit
}

/** Two contacts, a category and a location; every contact in a filter is linked to [linked]. */
internal class FakeRelatedRecords : RelatedRecords {
    val linked = RecordId.random()
    val contactList = MutableStateFlow(listOf(contact("c1"), contact("c2")))
    val locationList = MutableStateFlow(listOf(Location("l1", "Yard", Instant.EPOCH, Instant.EPOCH)))
    val categoryList = MutableStateFlow(listOf(Category("k1", null, "Tools")))

    override fun contacts() = contactList

    override fun categories() = categoryList

    override fun locations() = locationList

    override fun items(filter: RelatedFilter): Flow<Set<RecordId>?> =
        flowOf(if (filter.isEmpty) null else setOf(linked))

    private fun contact(id: String) = Contact(id, "Contact $id", null, emptyMap(), Instant.EPOCH, Instant.EPOCH)
}

/** Remembers what it was asked to delete; [failing] makes deletes fail like a broken database. */
internal class FakeItemDeleter : ItemDeleter {
    val deleted = mutableListOf<Set<RecordId>>()
    var failing = false

    override suspend fun impact(id: RecordId) = RecordDeletionImpact(0, 0)

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> {
        if (failing) throw android.database.SQLException("disk full")
        deleted += ids
        return ids
    }
}

internal object NoSource : ExportSource {
    override fun columns(format: ExportFormat): List<ExportColumn> = emptyList()

    override fun rows(selection: RecordSelection, format: ExportFormat): Flow<ExportRow> = flowOf()

    override suspend fun summary(selection: RecordSelection, format: ExportFormat): List<SummaryRow> = emptyList()
}
