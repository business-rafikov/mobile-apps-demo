package com.businessdatamanager.feature.export

import android.content.Context
import android.net.Uri
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportJob
import com.businessdatamanager.core.export.ExportOptions
import com.businessdatamanager.core.export.ExportRegion
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.export.ExportTexts
import com.businessdatamanager.core.export.ExportedFile
import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.export.ExportColumn
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.ExportSettingsRepository
import com.businessdatamanager.core.share.FileSharer
import com.businessdatamanager.core.share.SaveResult
import com.businessdatamanager.core.share.ShareApps
import com.businessdatamanager.core.share.ShareResult
import com.businessdatamanager.core.share.SharedFile
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update

internal object NoSource : ExportSource {
    override fun columns(format: ExportFormat): List<ExportColumn> = emptyList()

    override fun rows(selection: RecordSelection, format: ExportFormat): Flow<ExportRow> = flowOf()

    override suspend fun summary(selection: RecordSelection, format: ExportFormat): List<SummaryRow> = emptyList()
}

internal fun request(attachments: OwnerTable? = OwnerTable.ITEMS, hasAudio: Boolean = true) =
    ExportRequest(1, NoSource, RecordSelection.All, 1_260, attachments, hasAudio)

internal fun exported(file: File, isEncrypted: Boolean = false) = ExportedFile(
    file = file,
    format = ExportFormat.XLSX,
    mimeType = "",
    recordCount = 1_260,
    isEncrypted = isEncrypted,
    options = ExportOptions(FakeTexts(Locale.US), ExportRegion.Localized(Locale.US), ZoneOffset.UTC, Instant.EPOCH)
)

/** Records what is shared; [result] and [saved] are the outcomes. */
internal class FakeSharer : FileSharer {
    var result = ShareResult.OPENED
    var saved = SaveResult.SAVED
    val calls = mutableListOf<Pair<String, SharedFile?>>()

    override suspend fun apps(mimeType: String) = ShareApps(hasEmail = true)

    override fun email(activity: Context, shared: SharedFile) = result.also { calls += "email" to shared }

    override fun app(activity: Context, shared: SharedFile, packageName: String) =
        result.also { calls += packageName to shared }

    override fun more(activity: Context, shared: SharedFile) = result.also { calls += "more" to shared }

    override fun onReturned() {
        calls += "returned" to null
    }

    override suspend fun save(shared: SharedFile?, uri: Uri) = saved.also { calls += "save" to shared }
}

internal class FakeExports(override var request: ExportRequest? = request()) : ExportController {
    override val state = MutableStateFlow<ExportState>(ExportState.Idle)
    val jobs = mutableListOf<ExportJob>()

    override fun prepare(request: ExportRequest) {
        state.value = ExportState.Idle
    }

    override fun start(job: ExportJob) {
        jobs += job
    }

    override fun cancel() = Unit
}

internal class FakeExportSettings(initial: ExportSettings) : ExportSettingsRepository {
    override val exportSettings = MutableStateFlow(initial)

    override suspend fun update(transform: (ExportSettings) -> ExportSettings) = exportSettings.update(transform)
}

internal class FakeRememberedPassword(var password: String? = null) : RememberedPassword {
    override suspend fun load() = password?.toCharArray()

    override suspend fun save(password: CharArray) {
        this.password = password.concatToString()
    }
}

internal class FakeTexts(override val locale: Locale) : ExportTexts {
    override val yes = ""
    override val no = ""
    override val notSet = ""
    override val messenger = ""
    override val format = ""
    override val currency = ""
    override val records = ""
    override val summary = ""
    override val created = ""
    override val verifyResults = ""

    override fun label(text: TextRes) = ""

    override fun error(code: CalcErrorCode) = ""
}
