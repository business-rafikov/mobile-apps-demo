package com.businessdatamanager.core.share

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import com.businessdatamanager.core.l10n.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

/**
 * The words of an email in the export language (`claude/features/sharing.md`, *Mechanics*).
 *
 * @param appName the app's displayed name
 */
class ShareTexts(private val context: Context, @param:StringRes private val appName: Int) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, context.applicationInfo.labelRes)

    /**
     * The app name and the date; never anything about the file's content.
     *
     * @param formatting how the date is written; `null` = ISO
     */
    fun subject(locale: Locale, formatting: Locale?, date: LocalDate): String {
        val resources = resources(locale)
        return resources.getString(
            R.string.sharing_subject,
            resources.getString(appName),
            formatting?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(it).format(date) }
                ?: date.toString()
        )
    }

    /** Only for an unprotected file. */
    fun body(locale: Locale, recordCount: Int, format: String): String =
        resources(locale).getString(R.string.sharing_body, recordCount, format)

    private fun resources(locale: Locale) = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(locale) }
    ).resources
}
