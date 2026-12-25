package com.businessdatamanager.domain.master

import com.businessdatamanager.core.data.storage.DomainDatabaseHandle
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.ProfileExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.export.SummaryRow
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.domain.master.db.MasterDatabaseSource
import com.businessdatamanager.domain.master.db.OpenedMasterDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.util.Currency
import kotlinx.coroutines.flow.first

@Module
@InstallIn(SingletonComponent::class)
internal interface MasterDomainModule {
    @Binds
    fun bindDomainConfig(config: MasterDomainConfig): DomainConfig

    @Binds
    fun bindRecordStore(store: MasterRecordStore): RecordStore

    @Binds
    fun bindDatabaseSource(source: OpenedMasterDatabase): MasterDatabaseSource

    /** Lets `:core:data` close `domain.db` before deleting its files (encrypted-data cleanup). */
    @Binds
    @IntoSet
    fun bindDatabaseHandle(source: MasterDatabaseSource): DomainDatabaseHandle

    companion object {
        @Provides
        fun provideExportSource(
            config: DomainConfig,
            records: RecordStore,
            settings: SettingsRepository
        ): ExportSource = masterExportSource(config, records) { settings.currency.first() }
    }
}

/** The export profiles of the domain; the summary is the number of records (`claude/domain/main.md`). */
internal fun masterExportSource(
    config: DomainConfig,
    records: RecordStore,
    appCurrency: suspend () -> Currency?
): ExportSource = ProfileExportSource(
    config = config,
    reader = records,
    appCurrency = appCurrency,
    summaryValues = { selection, format ->
        val count = when (selection) {
            is RecordSelection.Ids -> records.existingIds(selection.ids).size
            is RecordSelection.Filtered -> records.count(selection.query)
            RecordSelection.All -> records.count(RecordQuery())
        }
        config.exportProfiles[format]?.summary.orEmpty().map {
            SummaryRow(it.label, ExportCell.Number(count.toBigDecimal()))
        }
    }
)
