package com.businessdatamanager.core.data

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.IOException

/** The bytes the app may still write on the volume of its data and cache (`claude/main/robustness.md`). */
fun interface FreeSpace {
    fun bytes(): Long
}

/** Whether [this] or one of its causes means that the device storage is full. */
fun Throwable.isStorageFull(): Boolean = generateSequence(this) { it.cause }.take(MAX_CAUSES).any {
    it is SQLiteFullException ||
        (it is ErrnoException && it.errno == OsConstants.ENOSPC) ||
        (it is IOException && it.message?.contains("ENOSPC") == true)
}

/** A chain of causes may be a circle. */
private const val MAX_CAUSES = 10

@Module
@InstallIn(SingletonComponent::class)
internal object StorageSpaceModule {
    @Provides
    fun provideFreeSpace(@ApplicationContext context: Context) = FreeSpace {
        val storage = context.getSystemService(StorageManager::class.java)
        try {
            storage.getAllocatableBytes(storage.getUuidForPath(context.cacheDir))
        } catch (_: IOException) {
            context.cacheDir.usableSpace
        }
    }
}
