package com.businessdatamanager.feature.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.calc.CalcResult
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.ui.display.FieldValueText

/**
 * The results of the domain's [calculations] for the entries in the form, read only (`claude/features/capture.md`,
 * *Item form*). Nothing is shown for a domain without calculations.
 *
 * @param values the valid entries; a field with an error has no value
 */
@Composable
internal fun CalculationResults(calculations: List<Calculation>, values: RecordValues, text: FieldValueText) {
    if (calculations.isEmpty()) return
    val results = remember(calculations, values) { calculations.map { it to it.compute(values) } }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        results.forEach { (calculation, result) ->
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                Text(
                    stringResource(calculation.label.resId),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text.format(calculation, result),
                    color = if (result is CalcResult.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        Text(
            stringResource(R.string.calculation_verify_results),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
