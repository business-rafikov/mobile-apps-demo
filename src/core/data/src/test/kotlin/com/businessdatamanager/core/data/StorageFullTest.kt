package com.businessdatamanager.core.data

import android.database.SQLException
import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which errors mean a full storage (claude/main/robustness.md, *Low storage & I/O errors*). */
@RunWith(RobolectricTestRunner::class)
class StorageFullTest {
    @Test
    fun aFullDatabaseOrDiskIsRecognized() {
        assertTrue(SQLiteFullException().isStorageFull())
        assertTrue(IOException(ErrnoException("write", OsConstants.ENOSPC)).isStorageFull())
        assertTrue(IOException("write failed: ENOSPC (No space left on device)").isStorageFull())
        assertTrue(IOException(IOException(SQLiteFullException())).isStorageFull())
    }

    @Test
    fun otherErrorsAreNot() {
        assertFalse(SQLException().isStorageFull())
        assertFalse(IOException("write failed").isStorageFull())
        assertFalse(IOException(ErrnoException("write", OsConstants.EACCES)).isStorageFull())
        val circle = IOException()
        circle.initCause(IOException(circle))
        assertFalse(circle.isStorageFull())
    }
}
