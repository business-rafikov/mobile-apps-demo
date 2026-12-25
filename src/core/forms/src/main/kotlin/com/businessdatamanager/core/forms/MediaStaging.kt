package com.businessdatamanager.core.forms

import androidx.lifecycle.SavedStateHandle

/**
 * The photo and clip changes of an existing record that wait for Save (`claude/features/capture.md`, *Item form*): new
 * photos and clips are stored at once, removals and the new order only on Save, and discarding deletes what was
 * added. IDs only, never content.
 *
 * @property original the photos and clips the record had when editing began
 * @property removed original photos and clips the user removed; still stored until Save
 * @property photoOrder the order the user arranged; empty = the stored order
 */
data class MediaStaging(
    val original: Set<String> = emptySet(),
    val removed: Set<String> = emptySet(),
    val photoOrder: List<String> = emptyList(),
    val clipOrder: List<String> = emptyList()
) {
    /** What the form shows of [stored]: without the removed ones, in the arranged [order]. */
    fun <T> shown(stored: List<T>, order: List<String>, id: (T) -> String): List<T> {
        val visible = stored.filterNot { id(it) in removed }
        if (order.isEmpty()) return visible
        val rank = order.withIndex().associate { (index, value) -> value to index }
        return visible.sortedBy { rank[id(it)] ?: Int.MAX_VALUE }
    }

    /** The named ID lists of a draft (`DraftEnvelope`). */
    fun toLists(): Map<String, List<String>> = mapOf(
        ORIGINAL to original.toList(),
        REMOVED to removed.toList(),
        PHOTO_ORDER to photoOrder,
        CLIP_ORDER to clipOrder
    )

    /** Keeps the staging in the saved state as plain lists. */
    fun saveTo(saved: SavedStateHandle) = toLists().forEach { (name, ids) -> saved[KEY_PREFIX + name] = ArrayList(ids) }

    companion object {
        private const val ORIGINAL = "original"
        private const val REMOVED = "removed"
        private const val PHOTO_ORDER = "photoOrder"
        private const val CLIP_ORDER = "clipOrder"
        private const val KEY_PREFIX = "capture.staging."

        fun fromLists(lists: Map<String, List<String>>) = MediaStaging(
            original = lists[ORIGINAL].orEmpty().toSet(),
            removed = lists[REMOVED].orEmpty().toSet(),
            photoOrder = lists[PHOTO_ORDER].orEmpty(),
            clipOrder = lists[CLIP_ORDER].orEmpty()
        )

        /** The staging kept by [saveTo]; `null` when there is none. */
        fun restore(saved: SavedStateHandle): MediaStaging? {
            if (!saved.contains(KEY_PREFIX + ORIGINAL)) return null
            return fromLists(
                listOf(ORIGINAL, REMOVED, PHOTO_ORDER, CLIP_ORDER).associateWith {
                    saved.get<ArrayList<String>>(KEY_PREFIX + it).orEmpty()
                }
            )
        }
    }
}
