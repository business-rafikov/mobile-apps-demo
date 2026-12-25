package com.businessdatamanager.core.model.export

import com.businessdatamanager.core.model.domain.DoubleAmount
import com.businessdatamanager.core.model.domain.def
import com.businessdatamanager.core.model.domain.label
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.CurrencySource
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.InputMask
import com.businessdatamanager.core.model.field.ScanFormat
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.text.TextRes
import java.math.BigDecimal
import java.util.Currency
import org.junit.Assert.assertEquals
import org.junit.Test

class FieldExportMapperTest {
    private val options = ChoiceOptions.Declared(
        listOf(ChoiceOption("cash", TextRes(10)), ChoiceOption("card", TextRes(11)))
    )

    @Test
    fun multiChoiceGetsOneBooleanColumnPerOption() {
        val field = def("methods", FieldType.MULTI_CHOICE, options)
        assertEquals(
            listOf(
                ExportColumn("methods.cash", ColumnHeader.Option(label, TextRes(10)), CellType.Boolean),
                ExportColumn("methods.card", ColumnHeader.Option(label, TextRes(11)), CellType.Boolean)
            ),
            FieldExportMapper.columns(field)
        )
        assertEquals(
            listOf(ExportCell.Bool(false), ExportCell.Bool(true)),
            FieldExportMapper.cells(field, mapOf(field.id to FieldValue.MultiChoice(setOf("card"))), null)
        )
        // No selection stored: every option is "No", never "Not set".
        assertEquals(
            listOf(ExportCell.Bool(false), ExportCell.Bool(false)),
            FieldExportMapper.cells(field, emptyMap(), null)
        )
    }

    @Test
    fun booleanNotSetIsExportedAsNullBool() {
        val field = def("paid", FieldType.BOOLEAN)
        assertEquals(listOf(ExportCell.Bool(null)), FieldExportMapper.cells(field, emptyMap(), null))
        assertEquals(
            listOf(ExportCell.Bool(true)),
            FieldExportMapper.cells(field, mapOf(field.id to FieldValue.Bool(true)), null)
        )
    }

    @Test
    fun otherMissingValuesAreEmpty() {
        assertEquals(listOf(ExportCell.Empty), FieldExportMapper.cells(def("t", FieldType.TEXT), emptyMap(), null))
    }

    @Test
    fun percentAndMoney() {
        val percent = def("rate", FieldType.PERCENT).copy(constraints = FieldConstraints(scale = 1))
        assertEquals(CellType.Percent(1), FieldExportMapper.columns(percent).single().type)
        assertEquals(
            listOf(ExportCell.Percent(BigDecimal("19.5"))),
            FieldExportMapper.cells(percent, mapOf(percent.id to FieldValue.Decimal(BigDecimal("19.5"))), null)
        )
        val money = def("price", FieldType.MONEY, currency = CurrencySource.FromField(FieldId("cur")))
        assertEquals(
            listOf(ExportCell.Money(BigDecimal("9.99"), "JPY")),
            FieldExportMapper.cells(
                money,
                mapOf(money.id to FieldValue.Decimal(BigDecimal("9.99")), FieldId("cur") to FieldValue.Choice("JPY")),
                null
            )
        )
    }

    @Test
    fun moneyWithoutOwnCurrencyUsesTheAppCurrency() {
        val money = def("price", FieldType.MONEY)
        val values = mapOf(money.id to FieldValue.Decimal(BigDecimal("9.99")))
        assertEquals(
            listOf(ExportCell.Money(BigDecimal("9.99"), "CHF")),
            FieldExportMapper.cells(money, values, Currency.getInstance("CHF"))
        )
        assertEquals(listOf(ExportCell.Number(BigDecimal("9.99"))), FieldExportMapper.cells(money, values, null))
    }

    @Test
    fun codesKeepLeadingZerosAndPlus() {
        val code = def("zip", FieldType.TEXT).copy(
            constraints = FieldConstraints(inputMask = InputMask(Regex("[0-9]{5}"), isCode = true))
        )
        assertEquals(CellType.StringCode, FieldExportMapper.columns(code).single().type)
        assertEquals(
            listOf(ExportCell.Code("01234")),
            FieldExportMapper.cells(code, mapOf(code.id to FieldValue.Text.of("01234")), null)
        )
        val phone = def("phone", FieldType.PHONE_E164)
        assertEquals(
            listOf(ExportCell.Code("+4930123456")),
            FieldExportMapper.cells(phone, mapOf(phone.id to FieldValue.Phone("+4930123456")), null)
        )
    }

    @Test
    fun choiceCarriesKeyAndLabel() {
        val field = def("method", FieldType.CHOICE, options)
        assertEquals(
            listOf(ExportCell.Choice("card", TextRes(11))),
            FieldExportMapper.cells(field, mapOf(field.id to FieldValue.Choice("card")), null)
        )
    }

    @Test
    fun messengerContacts() {
        val slack = def("slack", FieldType.MSG_SLACK)
        assertEquals(
            listOf(ExportCell.Code("acme/U012AB345CD")),
            FieldExportMapper.cells(
                slack,
                mapOf(slack.id to FieldValue.Messenger(MessengerContact(ContactKind.USERNAME, "U012AB345CD", "acme"))),
                null
            )
        )
        val general = def("other", FieldType.MSG_GENERAL)
        assertEquals(
            listOf(
                ExportColumn("other.messenger", ColumnHeader.MessengerName(label), CellType.Text),
                ExportColumn("other", ColumnHeader.Label(label), CellType.StringCode)
            ),
            FieldExportMapper.columns(general)
        )
        assertEquals(
            listOf(ExportCell.Text("Signal"), ExportCell.Code("+4930123456")),
            FieldExportMapper.cells(
                general,
                mapOf(
                    general.id to FieldValue.Messenger(
                        MessengerContact(ContactKind.PHONE, "+4930123456", messengerName = "Signal")
                    )
                ),
                null
            )
        )
    }

    @Test
    fun photoAndAudioHaveNoColumns() {
        assertEquals(emptyList<ExportColumn>(), FieldExportMapper.columns(def("p", FieldType.PHOTO)))
        assertEquals(emptyList<ExportColumn>(), FieldExportMapper.columns(def("a", FieldType.AUDIO)))
        val qr = def("q", FieldType.QR)
        assertEquals(emptyList<ExportColumn>(), FieldExportMapper.columns(qr))
        val secret = FieldValue.Scan(ScanFormat.QR, "secret")
        assertEquals(emptyList<ExportCell>(), FieldExportMapper.cells(qr, mapOf(qr.id to secret), null))
    }

    @Test
    fun barcodeGetsTextAndFormatColumns() {
        val field = def("item", FieldType.BARCODE)
        assertEquals(
            listOf(
                ExportColumn("item", ColumnHeader.Label(label), CellType.StringCode),
                ExportColumn("item.format", ColumnHeader.BarcodeFormat(label), CellType.StringCode)
            ),
            FieldExportMapper.columns(field)
        )
        assertEquals(
            listOf(ExportCell.Code("0012345678905"), ExportCell.Code("EAN_13")),
            FieldExportMapper.cells(
                field,
                mapOf(field.id to FieldValue.Scan(ScanFormat.EAN_13, "0012345678905")),
                null
            )
        )
        assertEquals(listOf(ExportCell.Empty, ExportCell.Empty), FieldExportMapper.cells(field, emptyMap(), null))
    }

    @Test
    fun calculationCells() {
        assertEquals(CellType.Money, FieldExportMapper.column(DoubleAmount).type)
        assertEquals(
            ExportCell.Money(BigDecimal("4"), "EUR"),
            FieldExportMapper.cell(
                DoubleAmount,
                DoubleAmount.compute(mapOf(FieldId("amount") to FieldValue.Decimal(BigDecimal("2")))),
                null
            )
        )
        assertEquals(ExportCell.Empty, FieldExportMapper.cell(DoubleAmount, DoubleAmount.compute(emptyMap()), null))
    }
}
