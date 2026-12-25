package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.text.TextRes
import kotlin.time.Duration

/**
 * Photos per record and their processing limits (`claude/features/capture.md`). Enforced by the common photo service.
 *
 * @property maxLongEdgePx maximum long edge after resizing
 * @property quality JPEG/WebP encoding quality, 1–100
 */
data class PhotoPolicy(
    val minCount: Int = 0,
    val maxCount: Int,
    val maxLongEdgePx: Int = DEFAULT_LONG_EDGE_PX,
    val quality: Int = DEFAULT_QUALITY
) {
    init {
        require(minCount in 0..maxCount) { "minCount must be between 0 and maxCount" }
        require(maxLongEdgePx > 0) { "maxLongEdgePx must be positive" }
        require(quality in 1..MAX_QUALITY) { "quality must be 1..100" }
    }

    companion object {
        const val DEFAULT_LONG_EDGE_PX = 2000
        const val DEFAULT_QUALITY = 85
        private const val MAX_QUALITY = 100

        /** For domains without photos. */
        val NONE = PhotoPolicy(maxCount = 0)
    }
}

/**
 * Audio clips per record and the maximum clip duration (`claude/features/capture.md`). Enforced by the audio service.
 */
data class AudioPolicy(val minCount: Int = 0, val maxCount: Int, val maxClipDuration: Duration) {
    init {
        require(minCount in 0..maxCount) { "minCount must be between 0 and maxCount" }
        require(maxCount > 0) { "maxCount must be positive" }
        require(maxClipDuration.isPositive()) { "maxClipDuration must be positive" }
    }
}

/** A record-list sort order. [fieldId] `null` = by creation time. */
data class SortOption(val id: String, val label: TextRes, val fieldId: FieldId?, val descending: Boolean)

/** A record-list filter on one field. */
data class FilterDefinition(val id: String, val label: TextRes, val fieldId: FieldId)
