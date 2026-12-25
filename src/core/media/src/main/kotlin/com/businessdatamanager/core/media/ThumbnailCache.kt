package com.businessdatamanager.core.media

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decoded thumbnails, in memory only and never in files (`claude/main/robustness.md`, *Performance*). All are
 * dropped as soon as the app is not visible any more, so none outlives a lock.
 */
@Singleton
internal class ThumbnailCache(maxBytes: Int) : ComponentCallbacks2 {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        (Runtime.getRuntime().maxMemory() / MEMORY_SHARE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    ) {
        context.registerComponentCallbacks(this)
    }

    private data class Key(val photoId: String, val maxEdgePx: Int)

    private val bitmaps = object : LruCache<Key, Bitmap>(maxBytes) {
        override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
    }

    /** Counts the removals, so that a thumbnail decoded meanwhile is not kept. */
    private val removals = AtomicInteger()

    /** The kept thumbnail, or the one that [decode] makes now. */
    suspend fun get(photoId: String, maxEdgePx: Int, decode: suspend () -> Bitmap?): Bitmap? {
        val key = Key(photoId, maxEdgePx)
        val before = removals.get()
        return bitmaps[key] ?: decode()?.also { if (removals.get() == before) bitmaps.put(key, it) }
    }

    fun remove(photoId: String) {
        removals.incrementAndGet()
        bitmaps.snapshot().keys.filter { it.photoId == photoId }.forEach(bitmaps::remove)
    }

    fun clear() {
        removals.incrementAndGet()
        bitmaps.evictAll()
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) clear()
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() = clear()

    private companion object {
        /** A sixteenth of the app's memory; a thumbnail takes about 250 KB. */
        const val MEMORY_SHARE = 16
    }
}
