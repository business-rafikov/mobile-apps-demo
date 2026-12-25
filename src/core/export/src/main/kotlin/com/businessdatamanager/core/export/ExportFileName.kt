package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.ExportFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Names of export files (`claude/features/export.md`, *File naming*). */
object ExportFileName {
    private val TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

    fun of(appShortName: String, createdAt: Instant, zone: ZoneId, records: Int, extension: String): String =
        "${start(appShortName, createdAt, zone)}_${records}records.$extension"

    fun backup(appShortName: String, createdAt: Instant, zone: ZoneId): String =
        "${start(appShortName, createdAt, zone)}_backup.zip"

    fun diagnostics(appShortName: String, createdAt: Instant, zone: ZoneId): String =
        "${start(appShortName, createdAt, zone)}_diagnostics.txt"

    private fun start(appShortName: String, createdAt: Instant, zone: ZoneId): String {
        val app = appShortName.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }
        return "${app}_${TIME.format(createdAt.atZone(zone))}"
    }
}

/** The extension of an unpacked data file. */
val ExportFormat.extension: String get() = name.lowercase(Locale.ROOT)
