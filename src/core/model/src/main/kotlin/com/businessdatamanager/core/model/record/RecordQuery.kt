package com.businessdatamanager.core.model.record

import com.businessdatamanager.core.model.field.FieldValue
import java.util.Locale

/**
 * Which records a list shows and in which order (`claude/features/records.md`, *Search, sort and filters*).
 *
 * @property sortId one of `DomainConfig.sortOptions`; `null` = the domain's default order
 * @property filters filter ID (`DomainConfig.filters`) to the value it must match
 * @property search free text matched in the domain's search fields; `null` = no search
 * @property ids only these records, whatever else narrows the list; `null` = every record. Common code uses it for
 *   filters by related records, which the domain does not know
 *   (`claude/decisions/0006-filtering-by-related-records.md`)
 * @property locale the formatting locale; text is sorted with its collator (`claude/main/localization.md` §5)
 */
data class RecordQuery(
    val sortId: String? = null,
    val filters: Map<String, FilterValue> = emptyMap(),
    val search: RecordSearch? = null,
    val ids: Set<RecordId>? = null,
    val locale: Locale = Locale.ROOT
)

/** What a filter matches: one value, or records without a value in the field. */
sealed interface FilterValue {
    data class Equals(val value: FieldValue) : FilterValue

    data object NotSet : FilterValue
}

/**
 * A record search. [text] is matched anywhere in a search field, after both sides were folded with [SearchFolding];
 * with [foldDiacritics] (the "Diacritic-insensitive search" setting) letters also match without their accents.
 */
data class RecordSearch(val text: String, val foldDiacritics: Boolean) {
    /** The folded search text a store compares with its folded columns; empty means no search. */
    val folded: String get() = SearchFolding.fold(text, foldDiacritics)
}

/** Opaque keyset cursor created by the record store; common code only passes it back. */
@JvmInline
value class PageKey(val value: String)

/** One page of a keyset-paged list. [next] is `null` on the last page. */
data class Page<T>(val items: List<T>, val next: PageKey?)
