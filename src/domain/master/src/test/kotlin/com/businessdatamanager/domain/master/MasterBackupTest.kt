package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.domain.master.TestStore.Companion.T0
import com.businessdatamanager.domain.master.TestStore.Companion.fullItem
import com.businessdatamanager.domain.master.TestStore.Companion.item
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MasterBackupTest {
    private val source = TestStore()
    private val target = TestStore()

    @After
    fun tearDown() {
        source.close()
        target.close()
    }

    @Test
    fun roundTripKeepsEveryItemAndField() = runBlocking {
        // More than one page of the dump.
        val records = listOf(fullItem()) + (0 until 1_100).map { item(createdAt = T0.plusMillis(it / 3L)) }
        records.forEach { source.store.save(it) }

        restore(dump(source), RestoreMode.REPLACE)

        assertEquals(records.size, target.store.count(RecordQuery()))
        records.forEach { assertEquals(it, target.store.load(it.id)) }
    }

    @Test
    fun replaceRemovesItemsThatAreNotInTheBackup() = runBlocking {
        val backedUp = item()
        source.store.save(backedUp)
        val local = item()
        target.store.save(local)

        restore(dump(source), RestoreMode.REPLACE)

        assertEquals(setOf(backedUp.id), target.store.existingIds(setOf(backedUp.id, local.id)))
    }

    @Test
    fun mergeKeepsTheLaterChangeAndTheExistingItemOnATie() = runBlocking {
        val newerInBackup = item(title = "Backup", updatedAt = T0.plusSeconds(2))
        val newerOnDevice = item(title = "Backup", updatedAt = T0.plusSeconds(1))
        val tie = item(title = "Backup", updatedAt = T0.plusSeconds(1))
        val onlyInBackup = item(title = "Backup")
        listOf(newerInBackup, newerOnDevice, tie, onlyInBackup).forEach { source.store.save(it) }
        val device = listOf(
            newerInBackup.renamed(updatedAt = T0.plusSeconds(1)),
            newerOnDevice.renamed(updatedAt = T0.plusSeconds(2)),
            tie.renamed(updatedAt = T0.plusSeconds(1))
        )
        val onlyOnDevice = item(title = "Device")
        (device + onlyOnDevice).forEach { target.store.save(it) }

        restore(dump(source), RestoreMode.MERGE)

        assertEquals(newerInBackup, target.store.load(newerInBackup.id))
        assertEquals(device[1], target.store.load(newerOnDevice.id))
        assertEquals(device[2], target.store.load(tie.id))
        assertEquals(onlyInBackup, target.store.load(onlyInBackup.id))
        assertEquals(onlyOnDevice, target.store.load(onlyOnDevice.id))
    }

    @Test
    fun timesInTheFutureCountAsNow() = runBlocking {
        val later = item(updatedAt = Instant.parse("2150-01-01T00:00:00Z"))
        source.store.save(later)

        restore(dump(source), RestoreMode.MERGE)

        val restored = checkNotNull(target.store.load(later.id))
        assertTrue(restored.updatedAt <= Instant.now())
        assertEquals(later.createdAt, restored.createdAt)
    }

    @Test
    fun anInvalidItemRollsBackTheWholeRestore() = runBlocking {
        val local = item()
        target.store.save(local)
        val valid = """{"id":"${item().id}","created_at":1,"updated_at":1,"title":"Valid"}"""
        val invalid = """{"id":"${item().id}","created_at":1,"updated_at":1,"title":"Bad","rate":"150"}"""

        assertRefused("""{"items":[$valid,$invalid]}""", RestoreMode.REPLACE)

        assertEquals(setOf(local.id), target.store.existingIds(setOf(local.id)))
        assertEquals(1, target.store.count(RecordQuery()))
    }

    @Test
    fun refusesMalformedDumps() {
        val id = item().id
        listOf(
            """{"records":[]}""",
            """{"items":[{"id":"$id","created_at":1,"updated_at":1}]}""",
            """{"items":[{"id":"not-a-uuid","created_at":1,"updated_at":1,"title":"x"}]}""",
            """{"items":[{"id":"$id","created_at":1,"updated_at":1,"title":"x","extra":"x"}]}""",
            """{"items":[{"id":"$id","created_at":1,"updated_at":1,"title":"x"},""" +
                """{"id":"$id","created_at":1,"updated_at":1,"title":"x"}]}""",
            """{"items":[{"id":"$id","created_at":"soon","updated_at":1,"title":"x"}]}""",
            """{"items":[{"id":"$id","created_at":1,"updated_at":${Long.MAX_VALUE},"title":"x"}]}""",
            """{"items":[]} {}"""
        ).forEach { assertRefused(it, RestoreMode.MERGE) }
    }

    @Test
    fun refusesAnItemThatIsListedTwice() = runBlocking {
        val twice = item()
        source.store.save(twice)
        val item = dump(source).substringAfter('[').substringBeforeLast(']')
        assertRefused("{\"items\":[$item,$item]}", RestoreMode.MERGE)
        // The second one comes after the first ones were written.
        val others = List(600) { item.replace(twice.id.value, RecordId.random().value) }.joinToString(",")
        assertRefused("{\"items\":[$item,$others,$item]}", RestoreMode.REPLACE)
    }

    @Test
    fun refusesNewerDumpVersions() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                target.store.restoreBackup(
                    """{"items":[]}""".byteInputStream(),
                    target.store.backupSchemaVersion + 1,
                    RestoreMode.MERGE
                )
            }
        }
    }

    private suspend fun dump(from: TestStore): String =
        ByteArrayOutputStream().also { from.store.writeBackup(it) }.toString(Charsets.UTF_8.name())

    private suspend fun restore(json: String, mode: RestoreMode) =
        target.store.restoreBackup(json.byteInputStream(), target.store.backupSchemaVersion, mode)

    private fun assertRefused(json: String, mode: RestoreMode) {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { restore(json, mode) } }
    }

    private fun Record.renamed(updatedAt: Instant) = copy(
        values = values + (MasterFields.TITLE to com.businessdatamanager.core.model.field.FieldValue.Text.of("Device")),
        updatedAt = updatedAt
    )
}
