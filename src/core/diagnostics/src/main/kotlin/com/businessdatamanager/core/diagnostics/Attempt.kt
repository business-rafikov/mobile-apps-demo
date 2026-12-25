package com.businessdatamanager.core.diagnostics

import android.database.SQLException
import java.io.IOException

/**
 * Runs [block], a write of a form or a setting. A failure of the database or of a file, or a value that is no longer
 * allowed because other records changed meanwhile, is recorded as [code] only and returned; `null` = it worked.
 */
suspend fun Diagnostics.attempt(code: String, contextTag: String, block: suspend () -> Unit): Exception? = try {
    block()
    null
} catch (e: SQLException) {
    report(e, code, contextTag)
    e
} catch (e: IOException) {
    report(e, code, contextTag)
    e
} catch (e: IllegalArgumentException) {
    report(e, code, contextTag)
    e
}
