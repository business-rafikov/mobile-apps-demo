package com.businessdatamanager.core.forms

import android.database.SQLException
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordReader
import java.io.IOException

/**
 * Adapts the record store's keyset paging to Paging 3 (`claude/main/architecture.md`, *Domain contracts*): the key is
 * the store's opaque cursor, `null` for the first page. Pages are only appended; a reload starts from the top.
 */
class RecordPagingSource(private val reader: RecordReader, private val query: RecordQuery) :
    PagingSource<PageKey, Record>() {
    override suspend fun load(params: LoadParams<PageKey>): LoadResult<PageKey, Record> = try {
        val page = reader.loadPage(query, params.key, params.loadSize)
        LoadResult.Page(data = page.items, prevKey = null, nextKey = page.next)
    } catch (e: SQLException) {
        LoadResult.Error(e)
    } catch (e: IOException) {
        LoadResult.Error(e)
    }

    /** Keyset cursors cannot be found again from a position, so a reload starts at the first page. */
    override fun getRefreshKey(state: PagingState<PageKey, Record>): PageKey? = null
}
