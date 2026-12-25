package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val drafts by lazy { data.drafts }

    @After
    fun tearDown() = data.close()

    @Test
    fun oneDraftPerOwner() = runBlocking {
        val owner = Owner.item(RecordId.random())
        drafts.save(owner, isNew = true, valuesJson = "{\"a\":1}")
        drafts.save(owner, isNew = true, valuesJson = "{\"a\":2}")

        assertEquals("{\"a\":2}", drafts.load(owner)!!.valuesJson)
        assertEquals(1, drafts.observe(OwnerTable.ITEMS).first().size)
        assertTrue(drafts.observe(OwnerTable.TASKS).first().isEmpty())
    }

    @Test
    fun deleteRemovesOnlyThatOwner() = runBlocking {
        val a = Owner.task(Validation.newId())
        val b = Owner.contact(Validation.newId())
        drafts.save(a, isNew = false, valuesJson = "{}")
        drafts.save(b, isNew = false, valuesJson = "{}")

        drafts.delete(a)

        assertNull(drafts.load(a))
        assertFalse(drafts.load(b) == null)
    }
}
