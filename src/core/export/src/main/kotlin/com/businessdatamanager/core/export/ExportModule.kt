package com.businessdatamanager.core.export

import android.content.Context
import com.businessdatamanager.core.data.AudioService
import com.businessdatamanager.core.data.CommonBackup
import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.data.OrphanSweep
import com.businessdatamanager.core.data.PhotoService
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.backup.BackupController
import com.businessdatamanager.core.export.backup.BackupRunner
import com.businessdatamanager.core.export.backup.RestoreController
import com.businessdatamanager.core.export.backup.RestoreRunner
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.share.ShareCache
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
internal object ExportModule {
    @Provides
    @Singleton
    fun provideExportController(
        cache: ShareCache,
        photos: PhotoService,
        audio: AudioService,
        freeSpace: FreeSpace,
        operations: LongOperations,
        diagnostics: Diagnostics
    ): ExportController = ExportRunner(
        cache = cache,
        attachments = { job ->
            job.request.attachments?.takeIf { job.includePhotos || job.includeAudio }
                ?.let { LinkedAttachments(photos, audio, it, job.includePhotos, job.includeAudio) }
        },
        freeSpace = freeSpace,
        diagnostics = diagnostics,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        operations = operations
    )

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideBackupController(
        cache: ShareCache,
        common: CommonBackup,
        records: RecordStore,
        freeSpace: FreeSpace,
        operations: LongOperations,
        diagnostics: Diagnostics
    ): BackupController = BackupRunner(
        cache = cache,
        common = common,
        domain = records,
        freeSpace = freeSpace,
        operations = operations,
        diagnostics = diagnostics,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideRestoreController(
        cache: ShareCache,
        common: CommonBackup,
        records: RecordStore,
        sweep: OrphanSweep,
        freeSpace: FreeSpace,
        operations: LongOperations,
        diagnostics: Diagnostics
    ): RestoreController = RestoreRunner(
        cache = cache,
        common = common,
        domain = records,
        sweep = { sweep.run(records) },
        freeSpace = freeSpace,
        operations = operations,
        diagnostics = diagnostics,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    @Provides
    fun provideExportTexts(@ApplicationContext context: Context) =
        ExportTextsFactory { locale, title -> ResourceExportTexts(context, locale, title) }
}
