package com.businessdatamanager.domain.master

import android.icu.text.Collator
import java.util.Locale

/**
 * Collation keys of item titles for the title sort (`claude/domain/domain-db.md`, *Derived columns*): ICU sort keys of
 * the formatting locale, which SQLite orders correctly as BLOBs. The locale is the one of the latest list query; items
 * saved before that query are given new keys when a title-sorted list is next loaded.
 */
internal class TitleCollation(initial: Locale = Locale.getDefault()) {
    private class Keys(val tag: String, val collator: Collator)

    @Volatile
    private var keys = keysFor(initial)

    /** The locale tag of the keys [key] makes now. */
    val tag: String get() = keys.tag

    /** Switches to [locale]; @return the locale tag. */
    fun use(locale: Locale): String {
        val tag = locale.toLanguageTag()
        if (tag != keys.tag) keys = keysFor(locale)
        return tag
    }

    fun key(title: String): ByteArray = keys.collator.getCollationKey(title).toByteArray()

    private fun keysFor(locale: Locale): Keys = Keys(locale.toLanguageTag(), Collator.getInstance(locale).freeze())
}
