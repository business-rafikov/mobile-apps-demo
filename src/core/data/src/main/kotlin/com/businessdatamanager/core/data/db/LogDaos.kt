package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
internal interface TermsAcceptanceDao {
    @Insert
    suspend fun insert(acceptance: TermsAcceptanceEntity)

    @Query("SELECT * FROM terms_acceptance ORDER BY id DESC LIMIT 1")
    suspend fun latest(): TermsAcceptanceEntity?

    @Query("SELECT * FROM terms_acceptance ORDER BY id DESC LIMIT 1")
    fun observeLatest(): Flow<TermsAcceptanceEntity?>

    @Query("SELECT * FROM terms_acceptance ORDER BY id DESC")
    suspend fun history(): List<TermsAcceptanceEntity>
}

@Dao
internal interface ExportLogDao {
    @Insert
    suspend fun insert(entry: ExportLogEntity)

    @Query("SELECT * FROM export_log ORDER BY exported_at DESC")
    fun observeAll(): Flow<List<ExportLogEntity>>

    @Query("SELECT * FROM export_log ORDER BY exported_at DESC")
    suspend fun all(): List<ExportLogEntity>

    @Query("DELETE FROM export_log WHERE exported_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Instant): Int

    @Query("DELETE FROM export_log")
    suspend fun deleteAll()
}

@Dao
internal interface SharingLogDao {
    @Insert
    suspend fun insert(entry: SharingLogEntity)

    @Query("SELECT * FROM sharing_log ORDER BY shared_at DESC")
    fun observeAll(): Flow<List<SharingLogEntity>>

    @Query("SELECT * FROM sharing_log ORDER BY shared_at DESC")
    suspend fun all(): List<SharingLogEntity>

    @Query("DELETE FROM sharing_log WHERE shared_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Instant): Int

    @Query("DELETE FROM sharing_log")
    suspend fun deleteAll()
}
