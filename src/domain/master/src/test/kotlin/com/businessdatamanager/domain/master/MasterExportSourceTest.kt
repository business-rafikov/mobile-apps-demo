package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordSearch
import com.businessdatamanager.domain.master.TestStore.Companion.item
import java.util.Locale
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MasterExportSourceTest {
    private val test = TestStore()
    private val config = MasterDomainConfig()
    private val source = masterExportSource(config, test.store) { null }

    @After
    fun tearDown() = test.close()

    @Test
    fun rowsAndTheRecordCountFollowTheSelection() = runBlocking {
        val apple = item(title = "Apple")
        val pear = item(title = "Pear")
        listOf(apple, pear).forEach { test.store.save(it) }
        val search = RecordQuery(locale = Locale.US, search = RecordSearch("pear", foldDiacritics = true))
        val selections = mapOf(
            RecordSelection.All to setOf(apple.id, pear.id),
            RecordSelection.Filtered(search) to setOf(pear.id),
            // A record deleted after it was selected is neither written nor counted.
            RecordSelection.Ids(setOf(apple.id, RecordId.random())) to setOf(apple.id)
        )
        ExportFormat.entries.forEach { format ->
            val label = config.exportProfiles.getValue(format).summary.single().label
            selections.forEach { (selection, ids) ->
                assertEquals(ids, source.rows(selection, format).toList().map { it.recordId }.toSet())
                assertEquals(
                    listOf(SummaryRow(label, ExportCell.Number(ids.size.toBigDecimal()))),
                    source.summary(selection, format)
                )
            }
        }
    }
}
