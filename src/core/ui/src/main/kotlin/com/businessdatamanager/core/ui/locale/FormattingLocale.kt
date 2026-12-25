package com.businessdatamanager.core.ui.locale

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

/** The region of the formatting locale (Settings → Region format); `null` keeps the region of the app language. */
val LocalFormatRegion = staticCompositionLocalOf<String?> { null }

/** The formatting locale: the app language with [LocalFormatRegion] (`claude/main/localization.md` §3). */
@Composable
fun formattingLocale(): Locale {
    val language = LocalConfiguration.current.locales[0]
    val region = LocalFormatRegion.current
    return remember(language, region) { language.withRegion(region) }
}

internal fun Locale.withRegion(region: String?): Locale =
    if (region == null || region == country) this else Locale.Builder().setLocale(this).setRegion(region).build()

/** The region of the first system locale that has one, not of the app language; `null` when none has. */
fun systemRegion(): String? {
    val locales = Resources.getSystem().configuration.locales
    return (0 until locales.size()).map { locales[it].country }.firstOrNull(REGION_CODE::matches)
}

private val REGION_CODE = Regex("[A-Z]{2}")
