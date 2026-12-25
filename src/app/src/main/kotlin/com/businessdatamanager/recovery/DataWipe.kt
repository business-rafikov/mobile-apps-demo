package com.businessdatamanager.recovery

import android.content.Context
import com.businessdatamanager.core.data.recovery.StoredDataWipe
import com.businessdatamanager.core.diagnostics.LocalDiagnostics
import com.businessdatamanager.core.settings.DataSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carries out a confirmed "Delete all data" (`claude/data/data-lifecycle.md`) at app start: the stored data, then the
 * temporary files, the settings and the diagnostics log. The request ends last, so an interrupted run is repeated.
 */
class DataWipe @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val stored: StoredDataWipe,
    private val settings: DataSettingsRepository,
    private val diagnostics: LocalDiagnostics
) {
    suspend fun isRequested(): Boolean = stored.isRequested()

    suspend fun request() = stored.request()

    /** @throws IOException when something could not be deleted */
    suspend fun run() {
        stored.run()
        withContext(Dispatchers.IO) {
            val files = context.cacheDir.listFiles().orEmpty()
            if (files.count { !it.deleteRecursively() } > 0) throw IOException("Temporary files could not be deleted")
        }
        settings.resetAll()
        diagnostics.clear()
        stored.finish()
    }
}
