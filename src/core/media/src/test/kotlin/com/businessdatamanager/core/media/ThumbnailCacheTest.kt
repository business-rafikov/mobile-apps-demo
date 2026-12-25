package com.businessdatamanager.core.media

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Thumbnails in memory (claude/main/robustness.md, *Performance*). */
@RunWith(RobolectricTestRunner::class)
class ThumbnailCacheTest {
    private val cache = ThumbnailCache(maxBytes = 1_000)
    private var decoded = 0

    /** 400 bytes. */
    private fun load(id: String) = runBlocking {
        cache.get(id, 10) {
            decoded++
            Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        }
    }

    @Test
    fun aThumbnailIsDecodedOnceUntilThereIsNoRoomForIt() {
        load("a")
        load("a")
        assertEquals(1, decoded)
        load("b")
        load("c")
        load("a")
        assertEquals("a had to make room", 4, decoded)
    }

    @Test
    fun aDeletedPhotoAndAHiddenAppLeaveNothing() {
        load("a")
        cache.remove("a")
        load("a")
        assertEquals(2, decoded)
        cache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        load("a")
        assertEquals(3, decoded)
    }

    @Test
    fun aPhotoDeletedWhileItIsDecodedIsNotKept() = runBlocking {
        cache.get("a", 10) {
            cache.remove("a")
            Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        }
        load("a")
        assertEquals(1, decoded)
    }

    @Test
    fun anUnreadablePhotoIsNotKept() = runBlocking {
        assertNull(cache.get("x", 10) { null })
        load("x")
        assertEquals(1, decoded)
    }
}
