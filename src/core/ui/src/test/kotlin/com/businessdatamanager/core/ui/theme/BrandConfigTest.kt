package com.businessdatamanager.core.ui.theme

import android.content.Context
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The brand values reach the theme (claude/main/architecture.md, *Theming & branding*). */
@RunWith(RobolectricTestRunner::class)
class BrandConfigTest {
    @get:Rule
    val compose = createComposeRule()

    private val sample = BrandConfig(
        lightColors = lightColorScheme(primary = Color.Green),
        typography = DefaultTypography.withFont(FontFamily.Serif),
        shapes = Shapes(medium = CutCornerShape(4.dp)),
        logo = 1
    )

    @Test
    fun `the values of the brand reach the theme`() {
        lateinit var theme: Seen
        compose.setContent { BusinessDataManagerTheme(darkTheme = false, brand = sample) { theme = seen() } }
        compose.runOnIdle {
            assertEquals(Color.Green, theme.colors.primary)
            assertEquals(FontFamily.Serif, theme.font)
            assertEquals(sample.shapes, theme.shapes)
            assertEquals(1, theme.logo)
        }
    }

    @Test
    fun `values that are not changed stay those of the main app`() {
        lateinit var theme: Seen
        compose.setContent {
            BusinessDataManagerTheme(darkTheme = true, brand = sample.copy(logo = null)) {
                theme =
                    seen()
            }
        }
        compose.runOnIdle {
            assertEquals(DefaultDarkColors.primary, theme.colors.primary)
            assertNull(theme.logo)
        }
    }

    @Test
    @Config(sdk = [31])
    fun `dynamic colours only when the brand turns them on`() {
        val device = dynamicLightColorScheme(ApplicationProvider.getApplicationContext<Context>()).primary
        lateinit var on: Seen
        lateinit var off: Seen
        compose.setContent {
            BusinessDataManagerTheme(darkTheme = false, brand = sample.copy(dynamicColor = true)) { on = seen() }
            BusinessDataManagerTheme(darkTheme = false, brand = sample) { off = seen() }
        }
        compose.runOnIdle {
            assertEquals(device, on.colors.primary)
            assertEquals(Color.Green, off.colors.primary)
        }
    }

    @Test
    fun `text of the main app brand is readable on its colours`() {
        listOf(DefaultLightColors, DefaultDarkColors).flatMap { it.textPairs() }.forEach { (text, background) ->
            val (dark, light) = listOf(text.luminance(), background.luminance()).sorted()
            assertTrue("$text on $background", (light + GLARE) / (dark + GLARE) >= MIN_CONTRAST)
        }
    }

    private fun ColorScheme.textPairs() = listOf(
        onPrimary to primary,
        onSecondary to secondary,
        onTertiary to tertiary,
        onSurface to surface,
        onSurfaceVariant to surface,
        primary to surface,
        onError to error
    )

    @Composable
    private fun seen() = Seen(
        MaterialTheme.colorScheme,
        MaterialTheme.typography.labelSmall.fontFamily,
        MaterialTheme.shapes,
        LocalBrandLogo.current
    )

    private class Seen(val colors: ColorScheme, val font: FontFamily?, val shapes: Shapes, val logo: Int?)

    private companion object {
        /** WCAG's contrast formula and its minimum for normal text. */
        const val GLARE = 0.05f
        const val MIN_CONTRAST = 4.5f
    }
}
