package com.businessdatamanager.core.ui.display

import android.icu.text.NumberFormat
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale

/** Exact numbers in the formatting [locale] with every decimal they have (`claude/main/localization.md` §6). */
internal class NumberText(private val locale: Locale) {
    fun percent(value: BigDecimal): String = NumberFormat.getPercentInstance(locale).apply {
        minimumFractionDigits = value.scale().coerceAtLeast(0)
    }.format(value.movePointLeft(PERCENT_POINTS))

    fun money(value: BigDecimal, currency: Currency): String = NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = android.icu.util.Currency.getInstance(currency.currencyCode)
        val digits = currency.defaultFractionDigits.coerceAtLeast(0)
        minimumFractionDigits = digits
        maximumFractionDigits = digits.coerceAtLeast(value.scale())
    }.format(value)

    fun plain(value: BigDecimal): String = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = value.scale().coerceAtLeast(0)
        maximumFractionDigits = value.scale().coerceAtLeast(0)
    }.format(value)

    private companion object {
        /** Percentage points to a fraction for ICU's percent format (`19.5` → `0.195`). */
        const val PERCENT_POINTS = 2
    }
}
