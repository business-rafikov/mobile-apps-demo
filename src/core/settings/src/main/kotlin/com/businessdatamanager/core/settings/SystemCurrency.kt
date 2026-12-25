package com.businessdatamanager.core.settings

import java.util.Currency
import java.util.Locale

/** The default of the Currency setting: the currency of the system region (claude/features/settings.md, *Currency*). */
fun interface SystemCurrency {
    /** `null` when no system locale has a region with a currency. */
    fun currency(): Currency?

    companion object {
        /** The first locale of [locales] whose region has a currency. */
        fun firstOf(locales: List<Locale>): Currency? = locales.firstNotNullOfOrNull { locale ->
            locale.country.takeIf { it.isNotEmpty() }?.let { runCatching { Currency.getInstance(locale) }.getOrNull() }
        }
    }
}
