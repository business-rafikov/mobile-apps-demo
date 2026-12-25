package com.businessdatamanager.core.diagnostics

import java.time.Instant

/**
 * One entry per line, fields separated by tabs, lists by `|`. Every field is a code, number or class/frame name,
 * none of which can contain these separators.
 */
internal object DiagnosticsEntryCodec {
    private const val FIELD = '\t'
    private const val LIST = '|'
    private const val FIELD_COUNT = 15

    fun encode(entry: DiagnosticsEntry): String = with(entry.environment) {
        listOf(
            entry.timestamp.toString(),
            entry.kind.name,
            entry.code,
            entry.contextTag,
            versionName,
            versionCode.toString(),
            domainId,
            apiLevel.toString(),
            manufacturer,
            model,
            languageTag,
            regionCode,
            storageEncrypted.toString(),
            entry.exceptionClasses.joinToString(LIST.toString()),
            entry.stackFrames.joinToString(LIST.toString())
        ).joinToString(FIELD.toString()) { it.clean() }
    }

    /** Returns null for a damaged line, which is then dropped. */
    fun decode(line: String): DiagnosticsEntry? {
        val f = line.split(FIELD)
        if (f.size != FIELD_COUNT) return null
        return runCatching {
            DiagnosticsEntry(
                timestamp = Instant.parse(f[0]),
                kind = EntryKind.valueOf(f[1]),
                code = f[2],
                contextTag = f[3],
                environment = DiagnosticsEnvironment(
                    versionName = f[4],
                    versionCode = f[5].toLong(),
                    domainId = f[6],
                    apiLevel = f[7].toInt(),
                    manufacturer = f[8],
                    model = f[9],
                    languageTag = f[10],
                    regionCode = f[11],
                    storageEncrypted = f[12].toBooleanStrict()
                ),
                exceptionClasses = f[13].toList(),
                stackFrames = f[14].toList()
            )
        }.getOrNull()
    }

    /** Timestamp of an encoded line without decoding the rest; null for a damaged line. */
    fun timestampOf(line: String): Instant? = runCatching { Instant.parse(line.substringBefore(FIELD)) }.getOrNull()

    private fun String.toList(): List<String> = if (isEmpty()) emptyList() else split(LIST)

    // Device names are free-form manufacturer text, so separators are replaced to keep the format intact.
    private fun String.clean(): String = map { if (it == FIELD || it == '\n' || it == '\r') ' ' else it }
        .joinToString("")
}
