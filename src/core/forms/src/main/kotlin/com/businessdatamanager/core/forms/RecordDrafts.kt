package com.businessdatamanager.core.forms

import com.businessdatamanager.core.data.DraftService
import com.businessdatamanager.core.data.Owner
import com.businessdatamanager.core.data.OwnerTable
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import kotlinx.coroutines.flow.first

/** A stored draft of a row: its ID, its encoded entries, its last autosave and whether the row is new. */
data class StoredDraft(val recordId: String, val valuesJson: String, val updatedAt: Instant, val isNew: Boolean)

/** The drafts of the rows of one table, as their form uses them (`claude/data/common-db.md`, `drafts`). */
interface RecordDrafts {
    /** The most recently changed draft of a new row other than [exceptRecordId], if any. */
    suspend fun newest(exceptRecordId: String): StoredDraft?

    suspend fun load(recordId: String): StoredDraft?

    suspend fun save(recordId: String, valuesJson: String, isNew: Boolean)

    suspend fun delete(recordId: String)
}

internal class DraftServiceRecordDrafts(private val drafts: DraftService, private val table: OwnerTable) :
    RecordDrafts {
    override suspend fun newest(exceptRecordId: String): StoredDraft? = drafts.observe(table).first()
        .firstOrNull { it.isNew && it.owner.id != exceptRecordId }
        ?.let { StoredDraft(it.owner.id, it.valuesJson, it.updatedAt, isNew = true) }

    override suspend fun load(recordId: String): StoredDraft? =
        drafts.load(owner(recordId))?.let { StoredDraft(recordId, it.valuesJson, it.updatedAt, it.isNew) }

    override suspend fun save(recordId: String, valuesJson: String, isNew: Boolean) =
        drafts.save(owner(recordId), isNew = isNew, valuesJson = valuesJson)

    override suspend fun delete(recordId: String) = drafts.delete(owner(recordId))

    private fun owner(recordId: String) = Owner(table, recordId)
}

/** The drafts of each table. */
fun interface DraftsOf {
    fun table(table: OwnerTable): RecordDrafts
}

@Module
@InstallIn(SingletonComponent::class)
internal object DraftsModule {
    @Provides
    fun provideDrafts(drafts: DraftService): DraftsOf = DraftsOf { DraftServiceRecordDrafts(drafts, it) }

    /** The drafts of the domain's items. */
    @Provides
    fun provideItemDrafts(drafts: DraftsOf): RecordDrafts = drafts.table(OwnerTable.ITEMS)
}

/** Entries of a form are written to its draft after this much quiet time (`claude/features/capture.md`, *Drafts*). */
const val AUTOSAVE_DELAY_MS = 1_000L
