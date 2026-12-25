package com.businessdatamanager.core.data

import androidx.room.Room
import com.businessdatamanager.core.data.db.CommonDatabase
import com.businessdatamanager.core.data.db.SystemDatabase
import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.SystemDatabaseSource
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.DiagnosticsEntry
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.record.Page
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordReader
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow
import org.robolectric.RuntimeEnvironment

/** An in-memory `common.db` and real Tink file encryption in a temporary folder. */
internal class TestData(root: File) {
    val database: CommonDatabase = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        CommonDatabase::class.java
    ).allowMainThreadQueries().build()

    val systemDatabase: SystemDatabase = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        SystemDatabase::class.java
    ).allowMainThreadQueries().build()

    val system = object : SystemDatabaseSource {
        override suspend fun database(): SystemDatabase = systemDatabase
    }

    var closed = false

    val source = object : CommonDatabaseSource {
        override suspend fun database(): CommonDatabase = database

        override suspend fun close() {
            closed = true
        }
    }

    val encryption = FakeEncryptionState()
    val filesRoot: File = root.resolve("files")
    val files = AttachmentFiles(filesRoot) { STREAMING_AEAD }
    val clock: Clock = Clock.systemUTC()

    fun photos(maxCount: Int = 3) = PhotoService(source, files, encryption, PhotoPolicy(maxCount = maxCount), clock)

    fun audio(policy: AudioPolicy? = AudioPolicy(maxCount = 2, maxClipDuration = 2.minutes)) =
        AudioService(source, files, encryption, policy, clock)

    val drafts by lazy { DraftService(source, clock) }
    val contacts by lazy { ContactService(source, drafts, clock) }
    val categories by lazy { CategoryService(source) }
    val itemCategories by lazy { ItemCategoryService(source) }
    val groups by lazy { GroupService(source) }
    val itemContacts by lazy { ItemContactService(source) }
    val taskLinks by lazy { TaskLinkService(source) }

    val locationLinks by lazy { LocationLinkService(source) }

    fun locations(photos: PhotoService = photos()) = LocationService(source, photos, drafts, clock)

    fun tasks(photos: PhotoService = photos(), audio: AudioService = audio()) =
        TaskService(source, photos, audio, drafts, clock)

    fun close() {
        database.close()
        systemDatabase.close()
    }

    companion object {
        val STREAMING_AEAD: StreamingAead by lazy {
            StreamingAeadConfig.register()
            KeysetHandle.generateNew(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB)
                .getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
        }
    }
}

internal class FakeEncryptionState(var encrypted: Boolean = false) : StorageEncryptionState {
    override suspend fun isEncrypted(): Boolean = encrypted

    override suspend fun setEncrypted(encrypted: Boolean) {
        this.encrypted = encrypted
    }
}

internal class RecordingDiagnostics :
    Diagnostics,
    DiagnosticsLog {
    val codes = mutableListOf<String>()

    /** What was asked of the stored log, in order. */
    val logCalls = mutableListOf<String>()
    var onConvert = {}

    override suspend fun entries(): List<DiagnosticsEntry> = emptyList()

    override suspend fun clear() {
        logCalls += "clear"
    }

    override suspend fun convert() {
        logCalls += "convert"
        onConvert()
    }

    override fun report(error: Throwable, code: String, contextTag: String) {
        codes += code
    }

    override fun event(code: String) {
        codes += code
    }
}

/** Only [existingIds] is used by the orphan sweep. */
internal class FakeRecords(private val existing: Set<RecordId>) : RecordReader {
    override suspend fun existingIds(candidates: Set<RecordId>): Set<RecordId> = candidates intersect existing

    override suspend fun countExpired(cutoff: Instant, zone: ZoneId): Int = error("unused")

    override suspend fun count(query: RecordQuery): Int = error("unused")

    override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> = error("unused")

    override suspend fun load(id: RecordId): Record? = error("unused")

    override fun observe(id: RecordId): Flow<Record?> = error("unused")

    override fun changes(): Flow<Unit> = error("unused")
}

internal fun File.withContent(bytes: ByteArray): File = apply {
    parentFile?.mkdirs()
    writeBytes(bytes)
}
