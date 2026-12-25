package com.businessdatamanager.core.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily

/**
 * The look of the app (`claude/main/architecture.md`, *Theming & branding*). The defaults are the main app brand; a
 * domain module that wants another look binds a `BrandConfig` with only the values it changes.
 *
 * @property dynamicColor on Android 12+ the colours follow the device's wallpaper instead of the two schemes
 * @property logo shown beside the app name on the main page, in its own colours; `null` = no logo
 */
@Immutable
data class BrandConfig(
    val lightColors: ColorScheme = DefaultLightColors,
    val darkColors: ColorScheme = DefaultDarkColors,
    val dynamicColor: Boolean = false,
    val typography: Typography = DefaultTypography,
    val shapes: Shapes = Shapes(),
    @param:DrawableRes val logo: Int? = null
)

/** The same text styles in the brand font [family]; Android draws characters the font lacks with a system font. */
fun Typography.withFont(family: FontFamily): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family)
)
