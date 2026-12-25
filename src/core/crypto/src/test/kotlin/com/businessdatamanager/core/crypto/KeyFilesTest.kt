package com.businessdatamanager.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KeyFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val directory by lazy { folder.root.resolve("crypto") }
    private val files by lazy { KeyFiles(directory) }

    @Test
    fun interruptedWriteKeepsTheOldContent() {
        files.write(KeyFiles.DATA_KEY, byteArrayOf(1, 2, 3))
        // A crash during the next write leaves only its temp file behind.
        directory.resolve("${KeyFiles.DATA_KEY}.tmp").writeBytes(byteArrayOf(9))

        assertArrayEquals(byteArrayOf(1, 2, 3), files.read(KeyFiles.DATA_KEY))
        files.sweepTemp()
        assertEquals(listOf(KeyFiles.DATA_KEY), directory.list()!!.toList())
    }

    @Test
    fun writeReplacesAndDeleteAllRemoves() {
        files.write(KeyFiles.DATA_KEY, byteArrayOf(1))
        files.write(KeyFiles.DATA_KEY, byteArrayOf(2))
        assertArrayEquals(byteArrayOf(2), files.read(KeyFiles.DATA_KEY))

        files.deleteAll()
        assertNull(files.read(KeyFiles.DATA_KEY))
        assertFalse(files.anyExists())
    }
}
