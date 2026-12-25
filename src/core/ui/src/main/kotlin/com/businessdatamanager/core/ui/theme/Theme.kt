package com.businessdatamanager.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** The icon style setting (claude/main/ui.md, *Icons*): `true` = multicolored, `false` = black and white. */
val LocalMulticoloredIcons = staticCompositionLocalOf { true }

/** The logo of [BrandConfig], if the brand has one. */
val LocalBrandLogo = staticCompositionLocalOf<Int?> { null }

/** The Material 3 theme with the values of the [brand]; every screen is inside it. */
@Composable
fun BusinessDataManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    multicoloredIcons: Boolean = true,
    brand: BrandConfig = BrandConfig(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        // Available on Android 12+.
        brand.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> brand.darkColors

        else -> brand.lightColors
    }

    CompositionLocalProvider(LocalMulticoloredIcons provides multicoloredIcons, LocalBrandLogo provides brand.logo) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = brand.typography,
            shapes = brand.shapes,
            content = content
        )
    }
}
