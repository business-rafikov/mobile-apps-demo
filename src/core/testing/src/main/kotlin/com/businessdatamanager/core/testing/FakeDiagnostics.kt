package com.businessdatamanager.core.testing

import com.businessdatamanager.core.diagnostics.Diagnostics

/** Keeps the codes of the reported errors. */
class FakeDiagnostics : Diagnostics {
    val codes = mutableListOf<String>()

    override fun report(error: Throwable, code: String, contextTag: String) {
        codes += code
    }

    override fun event(code: String) = Unit
}
