package com.businessdatamanager.core.diagnostics

/** The recorded entries, for "Send diagnostics" and everything that clears the log (claude/main/robustness.md). */
interface DiagnosticsLog {
    /** Oldest first. */
    suspend fun entries(): List<DiagnosticsEntry>

    suspend fun clear()

    /** Stores the log as storage encryption now asks; call it when the encryption or the keys changed. */
    suspend fun convert()
}
