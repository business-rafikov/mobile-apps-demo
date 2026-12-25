package com.businessdatamanager.core.diagnostics

/**
 * Local, privacy-safe error log (claude/main/robustness.md → Local diagnostics log). Only allow-listed fields are
 * recorded: never exception messages, user data or free text.
 */
interface Diagnostics {
    /**
     * Records a handled error. [code] and [contextTag] are developer-defined constants such as `export.write_failed`
     * and `export.xlsx.write` (lowercase, digits, `_`, dot-separated); anything else is replaced, never stored.
     */
    fun report(error: Throwable, code: String, contextTag: String)

    /** Records a key lifecycle event such as [EVENT_APP_START]. */
    fun event(code: String)

    companion object {
        const val EVENT_APP_START = "app.start"
    }
}
