package com.businessdatamanager.feature.capture

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.ui.display.FieldValueText
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import java.math.BigDecimal
import java.time.ZoneOffset
import java.util.Currency
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The read-only results below the fields (claude/features/capture.md, *Item form*). */
@RunWith(RobolectricTestRunner::class)
class CalculationResultsTest {
    @get:Rule
    val compose = createComposeRule()

    private val amount = FieldId("amount")
    private val total = SampleCalculation(amount, CalcOutputType.Money(), R.string.form_currency_title)

    private fun show(value: String?, calculations: List<Calculation> = listOf(total)) = compose.setContent {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val environment = FormEnvironment(Locale.GERMANY, Currency.getInstance("EUR"))
        CalculationResults(
            calculations,
            value?.let { mapOf(amount to FieldValue.Decimal(BigDecimal(it))) }.orEmpty(),
            FieldValueText(context.resources, LibPhoneNumbers.create(context), environment, ZoneOffset.UTC)
        )
    }

    @Test
    fun theResultIsFormattedAndCarriesTheNote() {
        show("617.25")
        compose.onNode(hasText("1.234,50", substring = true)).assertExists()
        compose.onNodeWithText("Verify results before official use.").assertExists()
    }

    @Test
    fun aMissingInputHasNoResult() {
        show(null)
        compose.onNode(hasText("Not set")).assertExists()
    }

    @Test
    fun anErrorIsNamed() {
        show("0")
        compose.onNode(hasText("Division by zero")).assertExists()
    }

    @Test
    fun aDomainWithoutCalculationsShowsNothing() {
        show("1", calculations = emptyList())
        compose.onRoot().onChildren().assertCountEquals(0)
    }
}
