package com.businessdatamanager.core.model.export

import com.businessdatamanager.core.model.calc.CalcOutputType
import com.businessdatamanager.core.model.calc.CalcResult
import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValidator
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.messenger.MessengerService
import java.util.Currency

/**
 * The one place that maps field types to export columns and cells (`claude/main/field-types.md`, *Export cell
 * type*), so no domain reimplements it. `PHOTO`, `AUDIO` and `QR` have no columns (a domain may export QR content
 * through its own [DomainExportColumn]); `MULTI_CHOICE` gets one boolean column per declared option; `MSG_GENERAL`
 * gets a messenger-name column and an identifier column; `BARCODE` gets a text column and a format column.
 */
object FieldExportMapper {
    fun columns(field: FieldDefinition): List<ExportColumn> {
        val key = field.id.value
        val label = ColumnHeader.Label(field.label)
        return when (field.type) {
            FieldType.PHOTO, FieldType.AUDIO, FieldType.QR -> emptyList()

            FieldType.MULTI_CHOICE -> declaredOptions(field).map {
                ExportColumn("$key.${it.key}", ColumnHeader.Option(field.label, it.label), CellType.Boolean)
            }

            FieldType.MSG_GENERAL -> listOf(
                ExportColumn("$key.messenger", ColumnHeader.MessengerName(field.label), CellType.Text),
                ExportColumn(key, label, CellType.StringCode)
            )

            FieldType.BARCODE -> listOf(
                ExportColumn(key, label, CellType.StringCode),
                ExportColumn("$key.format", ColumnHeader.BarcodeFormat(field.label), CellType.StringCode)
            )

            else -> listOf(ExportColumn(key, label, cellType(field)))
        }
    }

    /**
     * The cells of [field] for one record, matching [columns].
     *
     * @param appCurrency the app currency setting, for `MONEY` fields without their own currency
     * (claude/data/common-db.md)
     */
    fun cells(field: FieldDefinition, values: RecordValues, appCurrency: Currency?): List<ExportCell> {
        val value = values[field.id]
        return when (field.type) {
            FieldType.PHOTO, FieldType.AUDIO, FieldType.QR -> emptyList()

            FieldType.MULTI_CHOICE -> {
                val selected = (value as? FieldValue.MultiChoice)?.keys.orEmpty()
                declaredOptions(field).map { ExportCell.Bool(it.key in selected) }
            }

            FieldType.MSG_GENERAL -> {
                val contact = (value as? FieldValue.Messenger)?.contact
                listOf(
                    contact?.messengerName?.let { ExportCell.Text(it) } ?: ExportCell.Empty,
                    contact?.let { ExportCell.Code(it.identifier) } ?: ExportCell.Empty
                )
            }

            FieldType.BARCODE -> {
                val scan = value as? FieldValue.Scan
                listOf(
                    scan?.let { ExportCell.Code(it.text) } ?: ExportCell.Empty,
                    scan?.let { ExportCell.Code(it.format.name) } ?: ExportCell.Empty
                )
            }

            else -> listOf(cell(field, value, values, appCurrency))
        }
    }

    fun column(calculation: Calculation): ExportColumn {
        val type = when (val output = calculation.outputType) {
            is CalcOutputType.Number -> CellType.Number(output.scale)
            is CalcOutputType.Money -> CellType.Money
            is CalcOutputType.Percent -> CellType.Percent(output.scale)
        }
        return ExportColumn(calculation.id.value, ColumnHeader.Label(calculation.label), type)
    }

    /** @param appCurrency the currency of money results without their own currency code */
    fun cell(calculation: Calculation, result: CalcResult, appCurrency: Currency?): ExportCell = when (result) {
        CalcResult.Empty -> ExportCell.Empty

        is CalcResult.Error -> ExportCell.Error(result.code)

        is CalcResult.Value -> when (calculation.outputType) {
            is CalcOutputType.Number -> ExportCell.Number(result.value)

            is CalcOutputType.Percent -> ExportCell.Percent(result.value)

            is CalcOutputType.Money ->
                (result.currencyCode ?: appCurrency?.currencyCode)?.let { ExportCell.Money(result.value, it) }
                    ?: ExportCell.Number(result.value)
        }
    }

    private fun cellType(field: FieldDefinition): CellType = when (field.type) {
        FieldType.TEXT -> if (field.constraints.inputMask?.isCode == true) CellType.StringCode else CellType.Text
        FieldType.NUMBER -> CellType.Number(field.constraints.scale)
        FieldType.MONEY -> CellType.Money
        FieldType.PERCENT -> CellType.Percent(field.constraints.scale)
        FieldType.DATE -> CellType.Date
        FieldType.DATETIME -> CellType.DateTime
        FieldType.CHOICE -> CellType.Choice
        FieldType.BOOLEAN -> CellType.Boolean
        FieldType.MULTILINE, FieldType.EMAIL -> CellType.Text
        else -> CellType.StringCode // PHONE, PHONE_E164, MSG_*
    }

    private fun cell(
        field: FieldDefinition,
        value: FieldValue?,
        values: RecordValues,
        appCurrency: Currency?
    ): ExportCell = when (value) {
        null -> if (field.type == FieldType.BOOLEAN) ExportCell.Bool(null) else ExportCell.Empty

        is FieldValue.Text ->
            if (cellType(field) == CellType.StringCode) ExportCell.Code(value.value) else ExportCell.Text(value.value)

        is FieldValue.Decimal -> decimalCell(field, value, values, appCurrency)

        is FieldValue.Date -> ExportCell.Date(value.value)

        is FieldValue.DateTime -> ExportCell.DateTime(value.value)

        is FieldValue.Choice -> ExportCell.Choice(value.key, optionLabel(field, value.key))

        is FieldValue.Bool -> ExportCell.Bool(value.value)

        is FieldValue.Phone -> ExportCell.Code(value.value)

        is FieldValue.Messenger -> messengerCell(field, value)

        // MULTI_CHOICE and BARCODE are expanded in cells(); QR is never exported by common code.
        is FieldValue.MultiChoice, is FieldValue.Scan -> ExportCell.Empty
    }

    private fun messengerCell(field: FieldDefinition, value: FieldValue.Messenger) = ExportCell.Code(
        if (field.type.messenger == MessengerService.SLACK) {
            "${value.contact.workspace}/${value.contact.identifier}"
        } else {
            value.contact.identifier
        }
    )

    private fun decimalCell(
        field: FieldDefinition,
        value: FieldValue.Decimal,
        values: RecordValues,
        appCurrency: Currency?
    ): ExportCell = when (field.type) {
        FieldType.PERCENT -> ExportCell.Percent(value.value)

        FieldType.MONEY -> RecordValidator.resolveCurrency(field.currency, values, appCurrency)
            ?.let { ExportCell.Money(value.value, it.currencyCode) }
            ?: ExportCell.Number(value.value)

        else -> ExportCell.Number(value.value)
    }

    private fun declaredOptions(field: FieldDefinition) = (field.options as? ChoiceOptions.Declared)?.options.orEmpty()

    private fun optionLabel(field: FieldDefinition, key: String) =
        declaredOptions(field).firstOrNull { it.key == key }?.label
}
