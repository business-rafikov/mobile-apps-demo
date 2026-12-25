package com.businessdatamanager.core.model.field

import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.time.LocalDate

/**
 * One field of a domain record (`claude/domain/`). Forms, list and detail screens and exports are generated
 * from these definitions; common code never references domain field names.
 *
 * @property constraints validation parameters; which ones apply depends on [type] (`claude/main/field-types.md`)
 * @property options the options of a `CHOICE` / `MULTI_CHOICE` field
 * @property currency where a `MONEY` field takes its currency from; `null` = the app currency
 * (claude/data/common-db.md)
 * @property unit unit label of a `NUMBER` field
 * @property sensitive personal or otherwise sensitive data (`claude/main/privacy-legal.md`)
 * @property exported whether the field appears in exports by default
 */
data class FieldDefinition(
    val id: FieldId,
    val label: TextRes,
    val type: FieldType,
    val required: Boolean = false,
    val constraints: FieldConstraints = FieldConstraints(),
    val options: ChoiceOptions? = null,
    val currency: CurrencySource? = null,
    val unit: TextRes? = null,
    val sensitive: Boolean = false,
    val exported: Boolean = true
)

/** Validation parameters of a field. `null` = no limit. */
data class FieldConstraints(
    val minLength: Int? = null,
    val maxLength: Int? = null,
    val inputMask: InputMask? = null,
    /** Maximum number of fraction digits (`NUMBER`, `PERCENT`). `MONEY` uses the currency's fraction digits. */
    val scale: Int? = null,
    val min: BigDecimal? = null,
    val max: BigDecimal? = null,
    val minDate: LocalDate? = null,
    val maxDate: LocalDate? = null,
    val minSelected: Int? = null,
    val maxSelected: Int? = null,
    /** ISO 3166-1 alpha-2 region for phone numbers entered without `+`; `null` = region of the formatting locale. */
    val phoneDefaultRegion: String? = null,
    /** Linear formats a `BARCODE` field accepts; `null` = all of [ScanFormat.LINEAR]. */
    val barcodeFormats: Set<ScanFormat>? = null
)

/**
 * A `TEXT` input mask.
 *
 * @property pattern the whole value must match it
 * @property isCode the value is a code (ID, postal code): LTR field, exported as a string code
 */
data class InputMask(val pattern: Regex, val isCode: Boolean)

/** The options of a `CHOICE` or `MULTI_CHOICE` field. */
sealed interface ChoiceOptions {
    /** Options declared by the domain, in display and export order. */
    data class Declared(val options: List<ChoiceOption>) : ChoiceOptions

    /** All ISO 4217 currencies; labels come from the platform's localized currency names. */
    data object Currencies : ChoiceOptions
}

/** One declared option: a stable key that is stored, and its label. */
data class ChoiceOption(val key: String, val label: TextRes)

/**
 * Where a `MONEY` field takes its currency from, when not from the app currency setting
 * (`claude/features/settings.md`). Only for domains that need a fixed or a per-record currency.
 */
sealed interface CurrencySource {
    data class Fixed(val isoCode: String) : CurrencySource

    /** Another field of the same record, a `CHOICE` with [ChoiceOptions.Currencies]. */
    data class FromField(val fieldId: FieldId) : CurrencySource
}
