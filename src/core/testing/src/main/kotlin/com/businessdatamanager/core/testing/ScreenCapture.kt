package com.businessdatamanager.core.testing

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.businessdatamanager.core.ui.theme.BrandConfig
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.RuntimeEnvironment

/**
 * Captures screens in the app theme and compares them with the golden images of the module under test
 * (`claude/dev/testing.md`, *Screenshot tests*).
 *
 * @param prefix the start of every image name of the test, up to the first part that differs
 */
class ScreenCapture(private val prefix: String) {
    operator fun invoke(
        name: String,
        night: Boolean = false,
        rtl: Boolean = false,
        fontScale: Float = 1f,
        multicolored: Boolean = true,
        brand: BrandConfig = BrandConfig(),
        content: @Composable () -> Unit
    ) {
        if (night) RuntimeEnvironment.setQualifiers("+night")
        RuntimeEnvironment.setFontScale(fontScale)
        captureRoboImage("src/test/screenshots/$prefix$name.png") {
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                BusinessDataManagerTheme(isSystemInDarkTheme(), multicolored, brand) { content() }
            }
        }
    }
}
