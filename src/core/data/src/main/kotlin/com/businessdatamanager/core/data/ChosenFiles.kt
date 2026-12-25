package com.businessdatamanager.core.data

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Opens a file the user chose. It belongs to another app, whose errors arrive here as any unchecked exception, such as
 * an access that has ended.
 *
 * @throws IOException also for such an error
 */
fun ContentResolver.openChosen(uri: Uri): InputStream? = fromOtherApp { openInputStream(uri) }

/** As [openChosen], for writing the document the user created. */
fun ContentResolver.openCreated(uri: Uri): OutputStream? = fromOtherApp { openOutputStream(uri) }

private inline fun <T> fromOtherApp(open: () -> T): T = try {
    open()
} catch (expected: RuntimeException) {
    throw IOException("the other app failed", expected)
}
