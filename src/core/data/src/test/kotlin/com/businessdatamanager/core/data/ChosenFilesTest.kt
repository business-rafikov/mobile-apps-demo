package com.businessdatamanager.core.data

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.IOException
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** An app whose file the user chose cannot end this one. */
@RunWith(RobolectricTestRunner::class)
class ChosenFilesTest {
    class FailingProvider : ContentProvider() {
        override fun onCreate() = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            if (uri.lastPathSegment == "ended") throw SecurityException() else throw IllegalStateException()

        override fun query(
            uri: Uri,
            projection: Array<String>?,
            selection: String?,
            args: Array<String>?,
            order: String?
        ) = null

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    @Test
    fun anyErrorOfTheOtherAppIsAnIoError() {
        Robolectric.buildContentProvider(FailingProvider::class.java).create("other.app")
        val resolver = RuntimeEnvironment.getApplication().contentResolver

        listOf("ended", "broken").map { Uri.parse("content://other.app/$it") }.forEach { uri ->
            assertThrows(IOException::class.java) { resolver.openChosen(uri) }
            assertThrows(IOException::class.java) { resolver.openCreated(uri) }
        }
    }
}
