package com.businessdatamanager.core.share

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.businessdatamanager.core.data.openCreated
import com.businessdatamanager.core.diagnostics.Diagnostics
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Writes the documents the user created with the Storage Access Framework. */
internal class SavedDocuments(private val resolver: ContentResolver, private val diagnostics: Diagnostics) {
    /** @return whether the whole [file] was written */
    fun copy(file: File, uri: Uri): Boolean = try {
        val out = resolver.openCreated(uri) ?: throw FileNotFoundException()
        out.use { file.inputStream().use { input -> input.copyTo(it) } }
        true
    } catch (e: IOException) {
        diagnostics.report(e, "share.save_failed", "share.save")
        false
    }

    fun discard(uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (_: FileNotFoundException) {
            // Nothing was created.
        } catch (_: UnsupportedOperationException) {
            // This storage cannot delete documents.
        } catch (_: IllegalArgumentException) {
            // Not a document of a storage provider.
        } catch (_: SecurityException) {
            // The access ended.
        }
    }
}
