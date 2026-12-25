package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.CalcResult
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.calc.CalculationId
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportItem
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.CurrencySource
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.text.TextRes
import kotlin.time.Duration.Companion.minutes

internal val label = TextRes(1)

internal fun def(id: String, type: FieldType, options: ChoiceOptions? = null, currency: CurrencySource? = null) =
    FieldDefinition(FieldId(id), label, type, options = options, currency = currency)

/** Doubles the `amount` field. */
internal object DoubleAmount : Calculation {
    override val id = CalculationId("double_amount")
    override val label = TextRes(2)
    override val inputs = setOf(FieldId("amount"))
    override val outputType = CalcOutputType.Money(CurrencySource.Fixed("EUR"))

    override fun compute(values: RecordValues): CalcResult = (values[FieldId("amount")] as? FieldValue.Decimal)
        ?.let { CalcResult.Value(it.value.multiply(2.toBigDecimal()), "EUR") }
        ?: CalcResult.Empty
}

internal val testFields = listOf(
    def("title", FieldType.TEXT),
    def("amount", FieldType.MONEY, currency = CurrencySource.Fixed("EUR")),
    def("paid", FieldType.BOOLEAN),
    def(
        "methods",
        FieldType.MULTI_CHOICE,
        ChoiceOptions.Declared(listOf(ChoiceOption("cash", label), ChoiceOption("card", label)))
    ),
    def("other", FieldType.MSG_GENERAL),
    def("date", FieldType.DATE),
    def("photos", FieldType.PHOTO),
    def("voice", FieldType.AUDIO)
)

internal fun profilesOf(fields: List<FieldDefinition>) = ExportFormat.entries.associateWith {
    ExportProfile(fields.map { ExportItem.Field(it.id) } + ExportItem.Calc(DoubleAmount.id))
}

internal data class TestDomainConfig(
    override val domainId: String = "test",
    override val fields: List<FieldDefinition> = testFields,
    override val calculations: List<Calculation> = listOf(DoubleAmount),
    override val exportProfiles: Map<ExportFormat, ExportProfile> = profilesOf(fields),
    override val retentionDateField: FieldId? = FieldId("date"),
    override val photoPolicy: PhotoPolicy = PhotoPolicy(maxCount = 5),
    override val audioPolicy: AudioPolicy? = AudioPolicy(maxCount = 2, maxClipDuration = 2.minutes),
    override val listFields: List<FieldId> = listOf(FieldId("title")),
    override val sortOptions: List<SortOption> = emptyList(),
    override val filters: List<FilterDefinition> = emptyList(),
    override val searchFields: List<FieldId> = listOf(FieldId("title")),
    override val sections: List<DomainSection> = emptyList(),
    override val settings: DomainSettings? = null
) : DomainConfig
