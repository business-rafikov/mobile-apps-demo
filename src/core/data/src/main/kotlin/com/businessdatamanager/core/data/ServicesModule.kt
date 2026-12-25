package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.DomainDatabaseHandle
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.SystemDatabaseSource
import com.businessdatamanager.core.data.storage.compact
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.record.RecordStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

/** The public services of `:core:data` (`claude/data/common-db.md`, `claude/data/system-db.md`). */
@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions") // Hilt module: one provider per service.
internal object ServicesModule {
    private val clock: Clock = Clock.systemUTC()

    @Provides
    @Singleton
    fun providePhotoService(
        source: CommonDatabaseSource,
        files: AttachmentFiles,
        state: StorageEncryptionState,
        domain: DomainConfig
    ): PhotoService = PhotoService(source, files, state, domain.photoPolicy, clock)

    @Provides
    @Singleton
    fun provideAudioService(
        source: CommonDatabaseSource,
        files: AttachmentFiles,
        state: StorageEncryptionState,
        domain: DomainConfig
    ): AudioService = AudioService(source, files, state, domain.audioPolicy, clock)

    @Provides
    @Singleton
    fun provideDraftService(source: CommonDatabaseSource) = DraftService(source, clock)

    @Provides
    @Singleton
    fun provideContactService(source: CommonDatabaseSource, drafts: DraftService) =
        ContactService(source, drafts, clock)

    @Provides
    @Singleton
    fun provideTaskService(
        source: CommonDatabaseSource,
        photos: PhotoService,
        audio: AudioService,
        drafts: DraftService
    ) = TaskService(source, photos, audio, drafts, clock)

    @Provides
    @Singleton
    fun provideTaskLinkService(source: CommonDatabaseSource) = TaskLinkService(source)

    @Provides
    @Singleton
    fun provideLocationService(source: CommonDatabaseSource, photos: PhotoService, drafts: DraftService) =
        LocationService(source, photos, drafts, clock)

    @Provides
    @Singleton
    fun provideLocationLinkService(source: CommonDatabaseSource) = LocationLinkService(source)

    @Provides
    @Singleton
    fun provideCategoryService(source: CommonDatabaseSource) = CategoryService(source)

    @Provides
    @Singleton
    fun provideItemCategoryService(source: CommonDatabaseSource) = ItemCategoryService(source)

    @Provides
    @Singleton
    fun provideItemFilterService(source: CommonDatabaseSource) = ItemFilterService(source)

    @Provides
    @Singleton
    fun provideGroupService(source: CommonDatabaseSource) = GroupService(source)

    @Provides
    @Singleton
    fun provideItemContactService(source: CommonDatabaseSource) = ItemContactService(source)

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideOrphanSweep(
        photos: PhotoService,
        audio: AudioService,
        itemCategories: ItemCategoryService,
        itemContacts: ItemContactService,
        taskLinks: TaskLinkService,
        locationLinks: LocationLinkService,
        drafts: DraftService,
        tasks: TaskService,
        locations: LocationService,
        files: AttachmentFiles
    ) = OrphanSweep(
        photos,
        audio,
        itemCategories,
        itemContacts,
        taskLinks,
        locationLinks,
        drafts,
        tasks,
        locations,
        files,
        clock
    )

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideRecordDeleter(
        photos: PhotoService,
        audio: AudioService,
        itemCategories: ItemCategoryService,
        itemContacts: ItemContactService,
        taskLinks: TaskLinkService,
        locationLinks: LocationLinkService,
        drafts: DraftService,
        records: RecordStore
    ): RecordDeleter =
        RecordDeleter(photos, audio, itemCategories, itemContacts, taskLinks, locationLinks, drafts, records)

    @Provides
    fun provideItemDeleter(deleter: RecordDeleter): ItemDeleter = deleter

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideRetentionCleanup(
        records: RecordStore,
        items: RecordDeleter,
        tasks: TaskService,
        exports: ExportLogStore,
        shares: SharingLogStore,
        sweep: OrphanSweep,
        source: CommonDatabaseSource,
        domainDatabases: Set<@JvmSuppressWildcards DomainDatabaseHandle>
    ) = RetentionCleanup(records, items, tasks, ExpiredLogs(exports, shares), sweep) {
        source.database().compact()
        domainDatabases.forEach { it.compact() }
    }

    @Provides
    @Singleton
    fun provideTermsAcceptanceStore(source: SystemDatabaseSource) = TermsAcceptanceStore(source, clock)

    @Provides
    @Singleton
    fun provideExportLogStore(source: SystemDatabaseSource) = ExportLogStore(source, clock)

    @Provides
    @Singleton
    fun provideSharingLogStore(source: SystemDatabaseSource) = SharingLogStore(source, clock)
}
