package com.businessdatamanager.core.media.processing

import com.businessdatamanager.core.data.isStorageFull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The platform encoder answers only `false` when its stream fails. */
class PhotoEncodingTest {
    private object FullStorage : OutputStream() {
        override fun write(b: Int): Unit = throw IOException("write failed: ENOSPC (No space left on device)")
    }

    private fun platformEncoder(out: OutputStream): Boolean = try {
        out.write(byteArrayOf(1, 2, 3))
        true
    } catch (_: IOException) {
        false
    }

    @Test
    fun aFullStorageIsRecognized() {
        val error = assertThrows(IOException::class.java) { PhotoProcessor.encodeTo(FullStorage, ::platformEncoder) }
        assertTrue(error.isStorageFull())
    }

    @Test
    fun anotherFailureIsAnErrorOfTheFile() {
        val out = ByteArrayOutputStream()
        val error = assertThrows(IOException::class.java) { PhotoProcessor.encodeTo(out) { false } }
        assertFalse(error.isStorageFull())
        PhotoProcessor.encodeTo(out, ::platformEncoder)
        assertArrayEquals(byteArrayOf(1, 2, 3), out.toByteArray())
    }
}
