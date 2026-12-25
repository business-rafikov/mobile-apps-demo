package com.businessdatamanager.core.model.calc

import com.businessdatamanager.core.model.field.CurrencySource
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal

/** Stable key of a calculation, e.g. `line_net`. */
@JvmInline
value class CalculationId(val value: String) {
    init {
        require(PATTERN.matches(value)) { "Invalid calculation id" }
    }

    override fun toString(): String = value

    private companion object {
        val PATTERN = Regex("[a-z][a-z0-9_]{0,63}")
    }
}

/**
 * A domain calculation (`claude/features/calculations.md`): a pure function of the record's canonical values, with no
 * I/O, no Android dependencies and no formatted strings. Each domain implements its own calculations.
 */
interface Calculation {
    val id: CalculationId
    val label: TextRes

    /** The fields this calculation reads. Other calculations' results are not inputs; compute them again. */
    val inputs: Set<FieldId>
    val outputType: CalcOutputType

    /** Never throws: invalid or missing inputs give [CalcResult.Empty] or [CalcResult.Error]. */
    fun compute(values: RecordValues): CalcResult
}

/** What a calculation produces; decides how the result is shown and exported. */
sealed interface CalcOutputType {
    data class Number(val scale: Int) : CalcOutputType

    /** [currency] `null` = the app currency (`claude/features/settings.md`, claude/data/common-db.md). */
    data class Money(val currency: CurrencySource? = null) : CalcOutputType

    /** Percentage points, like the `PERCENT` field type. */
    data class Percent(val scale: Int) : CalcOutputType
}

/** Result of [Calculation.compute]. */
sealed interface CalcResult {
    /** @property currencyCode ISO 4217 code for [CalcOutputType.Money] results; `null` = the app currency */
    data class Value(val value: BigDecimal, val currencyCode: String? = null) : CalcResult

    /** A required input is missing. */
    data object Empty : CalcResult

    data class Error(val code: CalcErrorCode) : CalcResult
}

/** Why a calculation failed. The UI and exports show a localized message (`strings_calculation.xml`). */
enum class CalcErrorCode { DIVISION_BY_ZERO, OVERFLOW, INVALID_INPUT }
