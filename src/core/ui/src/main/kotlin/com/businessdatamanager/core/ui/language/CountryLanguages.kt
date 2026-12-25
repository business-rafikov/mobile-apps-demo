package com.businessdatamanager.core.ui.language

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale

/** The user's country for the language list (claude/main/localization.md §3, *Language list*). */
object CountryLanguages {
    /**
     * The region of the first system locale that has one, else the SIM's country, else the mobile network's (neither
     * needs a permission). Never stored or logged; `null` when unknown.
     */
    fun currentCountry(context: Context, systemLocales: List<Locale>): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return (systemLocales.map { it.country } + listOf(telephony?.simCountryIso, telephony?.networkCountryIso))
            .firstOrNull { !it.isNullOrBlank() && it.length == 2 }?.uppercase(Locale.ROOT)
    }
}
