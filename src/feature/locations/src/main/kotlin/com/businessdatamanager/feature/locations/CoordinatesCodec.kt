package com.businessdatamanager.feature.locations

import com.businessdatamanager.core.data.Coordinates
import java.time.Instant

/** Coordinates as text of the form's named list, so drafts and process death keep them. */
internal object CoordinatesCodec {
    private const val SEPARATOR = "|"
    private val PATTERN = Regex("""([^|]+)\|(-?\d+\.\d+)\|(-?\d+\.\d+)\|(\d{1,9})\|(\d{1,18})""")

    fun encode(value: Coordinates): String = listOf(
        value.id,
        value.latitude.toPlainString(),
        value.longitude.toPlainString(),
        value.accuracyMeters.toString(),
        value.takenAt.toEpochMilli().toString()
    ).joinToString(SEPARATOR)

    /** `null` for text that cannot be read. */
    fun decode(text: String): Coordinates? = PATTERN.matchEntire(text)?.groupValues?.let {
        Coordinates(
            id = it[1],
            latitude = it[2].toBigDecimal(),
            longitude = it[it.lastIndex - 2].toBigDecimal(),
            accuracyMeters = it[it.lastIndex - 1].toInt(),
            takenAt = Instant.ofEpochMilli(it.last().toLong())
        )
    }
}
