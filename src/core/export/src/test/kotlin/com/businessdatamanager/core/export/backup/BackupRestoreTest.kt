package com.businessdatamanager.core.export.backup

import android.app.Application
import com.businessdatamanager.core.data.BackupAttachment
import com.businessdatamanager.core.data.BackupContents
import com.businessdatamanager.core.data.BackupReader
import com.businessdatamanager.core.data.CommonBackup
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.model.record.DomainBackup
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.share.ShareCache
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Backups written and read as real ZIP files; the stored data is replaced by fakes. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupRestoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private val folder: File = context.cacheDir.resolve(ShareCache.DIRECTORY)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operations = LongOperations()
    private val codes = mutableListOf<String>()
    private var free = Long.MAX_VALUE
    private var swept = 0
    private val common = FakeCommon()
    private val domain = FakeDomain()

    private val diagnostics = object : Diagnostics {
        override fun report(error: Throwable, code: String, contextTag: String) {
            codes += code
        }

        override fun event(code: String) = Unit
    }

    private val backups = BackupRunner(ShareCache(context), common, domain, { free }, operations, diagnostics, scope)
    private val restores = RestoreRunner(
        cache = ShareCache(context),
        common = common,
        domain = domain,
        sweep = { swept++ },
        freeSpace = { free },
        operations = operations,
        diagnostics = diagnostics,
        scope = scope
    )

    @After
    fun tearDown() = scope.cancel()

    private suspend fun backupEnds() = withTimeout(10_000) {
        backups.state.first { it !is BackupState.Running }.also { operations.running.first { it == null } }
    }

    private suspend fun restoreEnds() = withTimeout(10_000) {
        restores.state.first { it !is RestoreState.Running }.also { operations.running.first { it == null } }
    }

    private suspend fun create(password: String? = null): File {
        backups.start(password?.toCharArray())
        return (backupEnds() as BackupState.Ready).backup.file
    }

    private suspend fun open(file: File): RestoreState {
        restores.open { file.inputStream() }
        return restoreEnds()
    }

    @Test
    fun aPlainBackupIsRestored() = runBlocking {
        val file = create()

        assertTrue(file.name.endsWith("_backup.zip"))
        assertFalse(ZipFile(file).use { it.isEncrypted })
        assertTrue(open(file) is RestoreState.Checked)
        restores.restore(RestoreMode.REPLACE)

        assertEquals(RestoreState.Done(droppedLinks = 2), restoreEnds())
        assertEquals("common", common.restored)
        assertEquals(mapOf("photos/a.jpg" to "photo", "audio/b.m4a" to "clip"), common.files)
        assertEquals("items REPLACE 3", domain.restored)
        assertEquals(1, swept)
        assertEquals(listOf(file.name), folder.list()?.toList())
    }

    @Test
    fun anEncryptedBackupNeedsItsPassword() = runBlocking {
        val password = "correct horse".toCharArray()
        backups.start(password)
        val file = (backupEnds() as BackupState.Ready).backup.file

        assertTrue(password.all { it == '\u0000' })
        assertTrue(ZipFile(file).use { zip -> zip.fileHeaders.all { it.isEncrypted } })
        assertEquals(RestoreState.NeedsPassword(isWrong = false), open(file))
        restores.unlock("wrong horse".toCharArray())
        assertEquals(RestoreState.NeedsPassword(isWrong = true), restoreEnds())
        val typed = "correct horse".toCharArray()
        restores.unlock(typed)
        assertTrue(restoreEnds() is RestoreState.Checked)
        restores.restore(RestoreMode.MERGE)

        assertTrue(restoreEnds() is RestoreState.Done)
        assertEquals("items MERGE 3", domain.restored)
        assertTrue(typed.all { it == '\u0000' })
    }

    @Test
    fun aPhotoDeletedMeanwhileIsLeftOut() = runBlocking {
        common.gone = "photos/a.jpg"

        val file = create()

        assertEquals(setOf("audio/b.m4a"), common.written)
        assertNull(ZipFile(file).use { it.getFileHeader("photos/a.jpg") })
    }

    @Test
    fun otherFilesAreNotBackups() = runBlocking {
        val problem = RestoreState.Idle(RestoreProblem.NOT_A_BACKUP)
        val text = File(context.filesDir, "text").apply { writeText("not a zip") }
        assertEquals(problem, open(text))
        val empty = File(context.filesDir, "empty.zip")
        ZipFile(empty).use { it.addFile(text) }
        assertEquals(problem, open(empty))
        assertEquals(
            problem,
            open(withManifest("""{"domain":"other","common_version":1,"domain_version":1,"created_at":0}"""))
        )
        assertEquals(problem, open(withManifest("[]")))
        val file = create()
        assertEquals(problem, open(text.apply { writeBytes(file.readBytes().copyOf(file.length().toInt() / 2)) }))
        common.isValid = false
        assertEquals(problem, open(file))
        assertNull(common.restored)
    }

    @Test
    fun aNewerBackupIsRefused() = runBlocking {
        val newer = RestoreState.Idle(RestoreProblem.NEWER)
        val manifest = """{"domain":"master","common_version":%d,"domain_version":%d,"created_at":0,"more":{}}"""
        assertEquals(newer, open(withManifest(manifest.format(2, 3))))
        assertEquals(newer, open(withManifest(manifest.format(1, 4))))
    }

    @Test
    fun aFailedRestoreLeavesNoCopy() = runBlocking {
        val file = create()
        open(file)
        domain.error = IOException("secret")
        restores.restore(RestoreMode.MERGE)

        assertEquals(RestoreState.Idle(RestoreProblem.FAILED), restoreEnds())
        assertEquals(listOf("backup.restore_failed"), codes)
        assertEquals(listOf(file.name), folder.list()?.toList())
    }

    @Test
    fun withoutEnoughSpaceNothingIsWritten() = runBlocking {
        free = 1_000
        backups.start(null)

        assertTrue(checkNotNull((backupEnds() as BackupState.Failed).missingBytes) > 0)
        assertTrue(folder.list().isNullOrEmpty())
    }

    @Test
    fun onlyOneOperationRunsAndCancellingLeavesNothing() = runBlocking {
        val opened = CompletableDeferred<Unit>()
        common.beforeOpen = {
            opened.complete(Unit)
            CompletableDeferred<Unit>().await()
        }
        backups.start(null)
        withTimeout(10_000) { opened.await() }

        restores.open { error("must not run") }
        assertEquals(RestoreState.Idle(), restores.state.value)
        assertEquals(LongOperation.BACKUP, operations.running.value)
        backups.cancel()

        assertEquals(BackupState.Idle, backupEnds())
        assertTrue(folder.list().isNullOrEmpty())
    }

    /** Once the data is being changed, a cancel comes too late. */
    @Test
    fun aRestoreCannotBeCancelledWhileItWrites() = runBlocking {
        open(create())
        common.whileWriting = { restores.cancel() }
        restores.restore(RestoreMode.MERGE)

        assertTrue(restoreEnds() is RestoreState.Done)
    }

    @Test
    fun aRestoreCancelledBeforeWritingChangesNothing() = runBlocking {
        open(create())
        common.beforeWriting = { restores.cancel() }
        restores.restore(RestoreMode.MERGE)

        assertEquals(RestoreState.Idle(), restoreEnds())
        assertNull(common.restored)
    }

    private fun withManifest(json: String): File {
        val file = File(context.filesDir, "manifest_${json.hashCode()}.zip")
        file.outputStream().use { out ->
            BackupArchiveWriter(out, null).use { zip ->
                runBlocking { zip.entry(BackupEntries.MANIFEST) { it.write(json.encodeToByteArray()) } }
            }
        }
        return file
    }

    private class FakeCommon : CommonBackup {
        private class Contents(override val entries: Set<String>) : BackupContents

        override val schemaVersion = 1
        var gone: String? = null
        var isValid = true
        var beforeOpen: suspend () -> Unit = {}
        var beforeWriting = {}
        var whileWriting = {}
        var written: Set<String>? = null
        var restored: String? = null
        val files = HashMap<String, String>()

        override fun databaseBytes() = 100L

        override suspend fun attachments() = listOf("photos/a.jpg" to "photo", "audio/b.m4a" to "clip")
            .map { (entry, content) ->
                BackupAttachment(entry, content.length.toLong()) {
                    beforeOpen()
                    if (entry == gone) throw FileNotFoundException()
                    content.byteInputStream()
                }
            }

        override suspend fun write(output: OutputStream, entries: Set<String>) {
            written = entries.toSet()
            output.write("common".encodeToByteArray())
        }

        override suspend fun check(dump: InputStream, exists: (entry: String) -> Boolean): BackupContents {
            require(isValid && dump.readBytes().decodeToString() == "common" && written.orEmpty().all(exists))
            return Contents(written.orEmpty())
        }

        override suspend fun restore(
            reader: BackupReader,
            contents: BackupContents,
            mode: RestoreMode,
            onWriting: () -> Unit,
            restoreItems: suspend () -> Unit
        ): Int {
            contents.entries.forEach { entry ->
                files[entry] = reader.attachment(entry).use { it.readBytes().decodeToString() }
            }
            beforeWriting()
            onWriting()
            whileWriting()
            restoreItems()
            restored = reader.dump().use { it.readBytes().decodeToString() }
            return 2
        }
    }

    private class FakeDomain : DomainBackup {
        override val backupSchemaVersion = 3
        var restored: String? = null
        var error: Exception? = null

        override suspend fun writeBackup(output: OutputStream) = output.write("items".encodeToByteArray())

        override suspend fun restoreBackup(input: InputStream, schemaVersion: Int, mode: RestoreMode) {
            error?.let { throw it }
            restored = "${input.readBytes().decodeToString()} $mode $schemaVersion"
        }
    }

    @Test
    fun aPartlyEncryptedBackupIsRefused() = runBlocking {
        val file = create("correct horse")
        val plain = File(context.filesDir, "items.json").apply { writeText("items") }
        ZipFile(file).use {
            it.removeFile("items.json")
            it.addFile(plain)
        }

        assertEquals(RestoreState.Idle(RestoreProblem.NOT_A_BACKUP), open(file))
    }

    @Test
    fun aCopyThatWouldFillTheStorageIsStopped() = runBlocking {
        val file = create()
        free = 1_000

        assertEquals(RestoreProblem.FAILED, (open(file) as RestoreState.Idle).problem)
        assertEquals(listOf(file.name), folder.list()?.toList())
    }

    @Test
    fun sizesThatCannotBeTrueAreRefused() {
        assertEquals(3L, totalSize(listOf(1, 0, 2)))
        listOf(listOf(-1L), listOf(Long.MAX_VALUE), List(3) { Long.MAX_VALUE / 3 }).forEach { sizes ->
            assertThrows(IllegalArgumentException::class.java) { totalSize(sizes) }
        }
    }

    @Test
    fun contentLargerThanAnnouncedIsRefused() {
        assertEquals("abc", LimitedSize("abc".byteInputStream(), size = 3).readBytes().decodeToString())
        assertThrows(ZipException::class.java) { LimitedSize("abcd".byteInputStream(), size = 3).readBytes() }
    }

    @Test
    fun deeplyNestedJsonIsRefused() {
        val inText = "{\"a\":\"" + "[".repeat(1_000) + "\"}"
        assertEquals(inText.length, LimitedJson(inText.byteInputStream()).readBytes().size)
        val wide = "[" + "[],".repeat(1_000) + "{}]"
        assertEquals(wide.length, LimitedJson(wide.byteInputStream()).readBytes().size)
        val deep = "{\"a\":" + "[".repeat(1_000)
        assertThrows(IllegalArgumentException::class.java) { LimitedJson(deep.byteInputStream()).readBytes() }
    }

    @Test
    fun onlyHugeSingleValuesAreRefused() {
        val quotes = """{"a":"x\\\"","b":[1,2]},"""
        val long = quotes.repeat(500_000)
        assertEquals(long.length, LimitedJson(long.byteInputStream()).readBytes().size)
        val huge = """{"a":"${",".repeat(9_000_000)}"}"""
        assertThrows(IllegalArgumentException::class.java) { LimitedJson(huge.byteInputStream()).readBytes() }
    }
}
