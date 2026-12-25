package com.businessdatamanager.core.media.processing

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/**
 * Temp files of capture in `cacheDir/tmp/` (`claude/features/capture.md`): the system camera's output and the input
 * and output of processing. Names are random UUIDs, never user data. Every user deletes its files right after use.
 */
internal class TempFiles(private val context: Context) {
    private val directory: File get() = context.cacheDir.resolve(DIRECTORY).apply { mkdirs() }

    fun newFile(extension: String): File = directory.resolve("${UUID.randomUUID()}.$extension")

    /** A `content://` URI the system camera may write to (the FileProvider grants access per request). */
    fun shareable(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private companion object {
        const val DIRECTORY = "tmp"
    }
}
