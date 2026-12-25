package com.businessdatamanager.core.forms

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordSearch
import com.businessdatamanager.core.model.record.RecordStore
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** The domain's items for choosing related items: page by page, searched like the Items list. */
class ItemPicker @Inject constructor(private val records: RecordStore, config: DomainConfig) {
    /** The items' headline: the domain's first list field. */
    val titleField: FieldDefinition? = config.listFields.firstOrNull()?.let { id -> config.fields.find { it.id == id } }

    val hasSearch: Boolean = config.searchFields.isNotEmpty()

    fun pages(search: String, fold: Boolean, locale: Locale): Flow<PagingData<Record>> {
        val query = RecordQuery(
            search = search.takeIf { it.isNotBlank() }?.let { RecordSearch(it, fold) },
            locale = locale
        )
        return Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            RecordPagingSource(records, query)
        }.flow
    }

    /** The chosen items that still exist, for showing them by name. */
    suspend fun load(ids: Collection<String>): List<Record> = ids.mapNotNull { records.load(RecordId(it)) }

    /** The headlines of the items that still exist and have one. */
    suspend fun names(ids: Collection<String>): List<String> = titleField?.let { field ->
        load(ids).mapNotNull { record ->
            when (val title = record.values[field.id]) {
                is FieldValue.Text -> title.value
                is FieldValue.Phone -> title.value
                is FieldValue.Decimal -> title.value.toPlainString()
                is FieldValue.Date -> title.value.toString()
                else -> null
            }
        }
    }.orEmpty()

    /** The chosen IDs that still exist, for saving links. */
    suspend fun existing(ids: Collection<String>): Set<String> =
        records.existingIds(ids.map(::RecordId).toSet()).map { it.value }.toSet()

    private companion object {
        const val PAGE_SIZE = 50
    }
}
