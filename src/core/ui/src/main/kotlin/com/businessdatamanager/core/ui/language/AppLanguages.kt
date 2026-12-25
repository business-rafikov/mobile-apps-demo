package com.businessdatamanager.core.ui.language

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.config.DomainProperties
import java.util.Locale

/**
 * The app language (claude/main/localization.md §3): the per-app locale of `AppCompatDelegate`, which Android 13+
 * keeps in the system per-app language setting and older versions through AppCompat's locale storage. `null` means
 * "System default".
 */
object AppLanguages {
    /**
     * The languages this build ships (`supportedLanguages`), as BCP-47 tags, each Latin transcription right after its
     * language (claude/main/localization.md §2).
     */
    val shipped: List<String> =
        ordered(DomainProperties.SUPPORTED_LANGUAGES.split(',').map { it.trim() }.filter { it.isNotEmpty() })

    /** [tags] in their order, with every `<language>-Latn` moved right after `<language>`. */
    fun ordered(tags: List<String>): List<String> {
        val transcriptions = tags.filter { it.endsWith(LATIN_SUFFIX) }
        val placed = tags.filterNot { it in transcriptions }.flatMap { tag ->
            listOf(tag) + transcriptions.filter { it == tag + LATIN_SUFFIX }
        }
        return placed + transcriptions.filterNot { it in placed }
    }

    /**
     * The language in its own name, e.g. "Français", "العربية", "Hindi (Latin)": the `languages_own_name` string of
     * that language's resources, so every language list shows the same names whatever the app language
     * (claude/main/localization.md §2, §3).
     */
    fun displayName(context: Context, tag: String): String {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
        }
        return context.createConfigurationContext(configuration).getString(R.string.languages_own_name)
    }

    /**
     * The first language of [system] that is in [shipped]: matched by language and region first, then by language.
     * A Latin transcription (`<language>-Latn`) is chosen only for a system language in Latin script, otherwise the
     * language in its own script. English when none matches.
     */
    fun systemLanguage(system: List<Locale>, shipped: List<String> = this.shipped): String {
        val candidates = shipped.map { it to Locale.forLanguageTag(it) }
        system.forEach { locale ->
            val latin = locale.script == LATIN
            val sameLanguage = candidates.filter { (_, c) -> c.language == locale.language }
                .sortedBy { (_, c) -> if ((c.script == LATIN) == latin) 0 else 1 }
            val sameRegion = sameLanguage.firstOrNull { (_, c) ->
                c.country.isNotEmpty() && c.country == locale.country
            }
            (sameRegion ?: sameLanguage.firstOrNull())?.let { return it.first }
        }
        return FALLBACK
    }

    /** The explicitly chosen language, or `null` for "System default". */
    fun current(): String? =
        AppCompatDelegate.getApplicationLocales().takeUnless { it.isEmpty }?.get(0)?.toLanguageTag()

    /** Applies [tag], or "System default" for `null`; the activity is recreated in the new language. */
    fun apply(tag: String?) {
        AppCompatDelegate.setApplicationLocales(
            if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        )
    }

    private const val FALLBACK = "en"
    private const val LATIN = "Latn"
    private const val LATIN_SUFFIX = "-Latn"
}
