package com.businessdatamanager.core.diagnostics

/**
 * The log as the plain text the user sees and sends (claude/main/robustness.md, *Send diagnostics*). English in every
 * app language, because only the developer reads it (claude/main/approvals.md).
 */
object DiagnosticsReport {
    /** @param entries not empty */
    fun of(entries: List<DiagnosticsEntry>): String = buildString {
        appendLine("Diagnostics report")
        appendLine("Entries: ${entries.size}")
        var environment: DiagnosticsEnvironment? = null
        entries.forEach { entry ->
            // Repeated only when it changed, e.g. after an update of the app.
            if (entry.environment != environment) {
                environment = entry.environment
                appendLine()
                appendEnvironment(entry.environment)
            }
            appendLine()
            appendEntry(entry)
        }
    }

    private fun StringBuilder.appendEnvironment(environment: DiagnosticsEnvironment) = with(environment) {
        appendLine("App: $domainId $versionName ($versionCode)")
        appendLine("Device: $manufacturer $model, Android API $apiLevel")
        appendLine("Language: $languageTag, region: ${regionCode.ifEmpty { DiagnosticsEntry.NONE }}")
        appendLine("Storage encryption: ${if (storageEncrypted) "on" else "off"}")
    }

    private fun StringBuilder.appendEntry(entry: DiagnosticsEntry) {
        val context = entry.contextTag.takeIf { it != DiagnosticsEntry.NONE }?.let { " [$it]" }.orEmpty()
        appendLine("${entry.timestamp} ${entry.kind} ${entry.code}$context")
        entry.exceptionClasses.forEachIndexed { index, name -> appendLine("  $index $name") }
        entry.stackFrames.forEach { appendLine("    at $it") }
    }
}
