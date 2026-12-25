package com.businessdatamanager.feature.settings.about

import android.os.Looper
import com.businessdatamanager.core.diagnostics.DiagnosticsEntry
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AboutViewModelTest {
    private var cleared = 0
    private val log = object : DiagnosticsLog {
        override suspend fun entries(): List<DiagnosticsEntry> = error("unused")

        override suspend fun clear() {
            cleared++
        }

        override suspend fun convert() = Unit
    }

    @Test
    fun clearsTheLogOnlyWhenAsked() {
        val viewModel = AboutViewModel(log)
        assertEquals(0, cleared)
        viewModel.clearDiagnostics()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, cleared)
    }
}
