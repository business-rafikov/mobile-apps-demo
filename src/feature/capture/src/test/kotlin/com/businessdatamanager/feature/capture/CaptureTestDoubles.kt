package com.businessdatamanager.feature.capture

import android.database.SQLException
import android.database.sqlite.SQLiteFullException
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.ItemDeleter
import com.businessdatamanager.core.data.RecordDeletionImpact
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.FilterDefinition
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.domain.SortOption
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.record.Page
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.testing.FakeAttachments
import com.businessdatamanager.core.testing.FakeDrafts
import java.io.InputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A small domain with one field of each kind the tests need; labels reuse a common string. */
internal class TestDomainConfig(minPhotos: Int = 0) : DomainConfig {
    override val domainId = "test"
    override val fields = listOf(
        field(TITLE, FieldType.TEXT).copy(required = true, constraints = FieldConstraints(maxLength = 20)),
        field(AMOUNT, FieldType.NUMBER).copy(constraints = FieldConstraints(scale = 2, min = BigDecimal.ZERO)),
        field(PHONE, FieldType.PHONE_E164),
        field(DONE, FieldType.BOOLEAN),
        field(CODE, FieldType.BARCODE)
    )
    override val calculations: List<Calculation> = emptyList()
    override val exportProfiles: Map<ExportFormat, ExportProfile> = emptyMap()
    override val retentionDateField: FieldId? = null
    override val photoPolicy = PhotoPolicy(minCount = minPhotos, maxCount = 3)
    override val audioPolicy: AudioPolicy? = null
    override val listFields = listOf(TITLE)
    override val sortOptions: List<SortOption> = emptyList()
    override val filters: List<FilterDefinition> = emptyList()
    override val searchFields: List<FieldId> = emptyList()

    companion object {
        val TITLE = FieldId("title")
        val AMOUNT = FieldId("amount")
        val PHONE = FieldId("phone")
        val DONE = FieldId("done")
        val CODE = FieldId("code")

        private fun field(id: FieldId, type: FieldType) = FieldDefinition(
            id = id,
            label = TextRes(com.businessdatamanager.core.l10n.R.string.home_action_new_item),
            type = type
        )
    }
}

/** Keeps saved records in memory; [failing] makes saves fail like a full or broken database. */
internal class FakeRecordStore : RecordStore {
    val saved = mutableListOf<Record>()
    var failing = false
    var isFull = false

    override suspend fun save(record: Record) {
        if (isFull) throw SQLiteFullException()
        if (failing) throw SQLException("disk full")
        saved.removeAll { it.id == record.id }
        saved += record
    }

    override suspend fun count(query: RecordQuery) = saved.size

    override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> = error("not used")

    override suspend fun load(id: RecordId) = saved.firstOrNull { it.id == id }

    override fun observe(id: RecordId): Flow<Record?> = flowOf(saved.firstOrNull { it.id == id })

    override fun changes(): Flow<Unit> = flowOf(Unit)

    override suspend fun existingIds(candidates: Set<RecordId>) = candidates.filter { id ->
        saved.any { it.id == id }
    }.toSet()

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> =
        saved.map { it.id }.filter { it in ids }.toSet().also { gone -> saved.removeAll { it.id in gone } }

    override suspend fun countExpired(cutoff: Instant, zone: ZoneId): Int = 0

    override suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId> = emptySet()

    override suspend fun deleteAll() = saved.clear()

    override val backupSchemaVersion = 1

    override suspend fun writeBackup(output: OutputStream) = Unit

    override suspend fun restoreBackup(input: InputStream, schemaVersion: Int, mode: RestoreMode) = Unit
}

/** Deletes from the fake store and the fake attachments, like the common deleter. */
internal class FakeDeleter(
    private val store: FakeRecordStore,
    private val attachments: FakeAttachments,
    private val drafts: FakeDrafts
) : ItemDeleter {
    var failing = false

    override suspend fun impact(id: RecordId) =
        RecordDeletionImpact(attachments.photos.value[id.value].orEmpty().size, 0)

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> {
        if (failing) throw SQLException("disk full")
        return store.delete(ids).onEach {
            attachments.deleteAll(it.value)
            drafts.delete(it.value)
        }
    }
}

/** Categories and item links in memory. */
internal class FakeCategoryLinks : ItemCategoryLinks {
    val all = MutableStateFlow<List<Category>>(emptyList())
    val links = mutableMapOf<String, Set<String>>()

    override fun categories(): Flow<List<Category>> = all

    override suspend fun categoriesOf(itemId: String) = links[itemId].orEmpty()

    override suspend fun set(itemId: String, categoryIds: Set<String>) {
        links[itemId] = categoryIds intersect all.value.map { it.id }.toSet()
    }
}

/** Contacts and item links in memory. */
internal class FakeContactLinks : ItemContactLinks {
    val all = MutableStateFlow<List<com.businessdatamanager.core.data.Contact>>(emptyList())
    val links = mutableMapOf<String, Set<String>>()

    override fun contacts(): Flow<List<com.businessdatamanager.core.data.Contact>> = all

    override suspend fun contactsOf(itemId: String) = links[itemId].orEmpty()

    override suspend fun set(itemId: String, contactIds: Set<String>) {
        links[itemId] = contactIds intersect all.value.map { it.id }.toSet()
    }
}
