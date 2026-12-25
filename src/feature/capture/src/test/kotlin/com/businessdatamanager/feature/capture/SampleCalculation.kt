package com.businessdatamanager.feature.capture

import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.CalcResult
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.calc.CalculationId
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal

/** Doubles an amount; an amount of zero is an error. The label is a common string. */
internal class SampleCalculation(private val input: FieldId, override val outputType: CalcOutputType, label: Int) :
    Calculation {
    override val id = CalculationId("sample")
    override val label = TextRes(label)
    override val inputs = setOf(input)

    override fun compute(values: RecordValues): CalcResult {
        val amount = (values[input] as? FieldValue.Decimal)?.value
        return when {
            amount == null -> CalcResult.Empty
            amount.signum() == 0 -> CalcResult.Error(CalcErrorCode.DIVISION_BY_ZERO)
            else -> CalcResult.Value(amount.multiply(BigDecimal.valueOf(2)))
        }
    }
}
