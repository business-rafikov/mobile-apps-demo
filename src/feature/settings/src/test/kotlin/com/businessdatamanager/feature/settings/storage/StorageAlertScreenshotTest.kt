package com.businessdatamanager.feature.settings.storage

import androidx.compose.runtime.Composable
import com.businessdatamanager.core.testing.ScreenCapture
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class StorageAlertScreenshotTest {
    private val screen = ScreenCapture("storage_")

    @Test
    fun alert() = capture("alert")

    @Test
    fun alertDark() = capture("alert_dark", night = true)

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun alertRtl() = capture("alert_rtl", rtl = true)

    @Test
    fun alertFont2x() = capture("alert_font_2x", fontScale = 2f)

    @Composable
    private fun Alert() = StorageAlertCard("1.2 GB", {}, {}, {})

    private fun capture(name: String, night: Boolean = false, rtl: Boolean = false, fontScale: Float = 1f) =
        screen(name, night, rtl, fontScale) { Alert() }
}
