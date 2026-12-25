package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.calc.CalculationId
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ColumnHeader
import com.businessdatamanager.core.model.export.DomainExportColumn
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportColumn
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportItem
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.CurrencySource
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.ScanFormat
import com.businessdatamanager.core.model.text.IconRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainConfigCheckerTest {
    private fun codes(config: DomainConfig) = DomainConfigChecker.check(config).map { it.code }.toSet()

    private fun withFields(vararg extra: FieldDefinition) = TestDomainConfig(fields = testFields + extra)

    @Test
    fun validConfigHasNoProblems() {
        assertTrue(DomainConfigChecker.check(TestDomainConfig()).isEmpty())
        DomainConfigChecker.requireValid(TestDomainConfig())
    }

    @Test(expected = IllegalStateException::class)
    fun requireValidThrows() {
        DomainConfigChecker.requireValid(withFields(def("title", FieldType.TEXT)))
    }

    @Test
    fun duplicates() {
        // The duplicate field also gives a duplicate export column.
        assertEquals(
            setOf(ConfigProblemCode.DUPLICATE_FIELD_ID, ConfigProblemCode.DUPLICATE_EXPORT_COLUMN),
            codes(withFields(def("title", FieldType.TEXT)))
        )
        assertEquals(
            setOf(ConfigProblemCode.DUPLICATE_OPTION_KEY),
            codes(
                withFields(
                    def(
                        "x",
                        FieldType.CHOICE,
                        ChoiceOptions.Declared(listOf(ChoiceOption("a", label), ChoiceOption("a", label)))
                    )
                )
            )
        )
        assertEquals(
            setOf(ConfigProblemCode.DUPLICATE_CALCULATION_ID),
            codes(TestDomainConfig(calculations = listOf(DoubleAmount, DoubleAmount)))
        )
    }

    @Test
    fun choices() {
        assertEquals(setOf(ConfigProblemCode.CHOICE_WITHOUT_OPTIONS), codes(withFields(def("x", FieldType.CHOICE))))
        assertEquals(
            setOf(ConfigProblemCode.MULTI_CHOICE_WITH_CURRENCIES),
            codes(withFields(def("x", FieldType.MULTI_CHOICE, ChoiceOptions.Currencies)))
        )
    }

    @Test
    fun moneyCurrency() {
        // No own currency: the app currency (claude/data/common-db.md).
        assertTrue(codes(withFields(def("x", FieldType.MONEY))).isEmpty())
        assertEquals(
            setOf(ConfigProblemCode.INVALID_CURRENCY_SOURCE),
            codes(withFields(def("x", FieldType.MONEY, currency = CurrencySource.Fixed("EURO"))))
        )
        // Points to a field that is not a currency choice.
        assertEquals(
            setOf(ConfigProblemCode.INVALID_CURRENCY_SOURCE),
            codes(withFields(def("x", FieldType.MONEY, currency = CurrencySource.FromField(FieldId("title")))))
        )
        assertTrue(
            codes(
                withFields(
                    def("cur", FieldType.CHOICE, ChoiceOptions.Currencies),
                    def("x", FieldType.MONEY, currency = CurrencySource.FromField(FieldId("cur")))
                )
            ).isEmpty()
        )
    }

    @Test
    fun unknownReferences() {
        assertEquals(
            setOf(ConfigProblemCode.UNKNOWN_FIELD),
            codes(TestDomainConfig(listFields = listOf(FieldId("missing"))))
        )
        assertEquals(
            setOf(ConfigProblemCode.UNKNOWN_CALCULATION),
            codes(
                TestDomainConfig(
                    exportProfiles = ExportFormat.entries.associateWith {
                        ExportProfile(listOf(ExportItem.Calc(CalculationId("missing"))))
                    }
                )
            )
        )
    }

    @Test
    fun filtersNeedChoiceOrBooleanFieldsAndSearchNeedsTextFields() {
        assertEquals(
            emptySet<ConfigProblemCode>(),
            codes(TestDomainConfig(filters = listOf(FilterDefinition("paid", label, FieldId("paid")))))
        )
        assertEquals(
            setOf(ConfigProblemCode.FILTER_FIELD_NOT_CHOICE_OR_BOOLEAN),
            codes(TestDomainConfig(filters = listOf(FilterDefinition("date", label, FieldId("date")))))
        )
        assertEquals(
            setOf(ConfigProblemCode.SEARCH_FIELD_NOT_TEXT),
            codes(TestDomainConfig(searchFields = listOf(FieldId("amount"))))
        )
        assertEquals(
            setOf(ConfigProblemCode.UNKNOWN_FIELD),
            codes(TestDomainConfig(searchFields = listOf(FieldId("missing"))))
        )
    }

    @Test
    fun retentionFieldMustBeADate() {
        assertEquals(
            setOf(ConfigProblemCode.RETENTION_FIELD_NOT_DATE),
            codes(TestDomainConfig(retentionDateField = FieldId("title")))
        )
    }

    @Test
    fun photoAndAudio() {
        assertEquals(
            setOf(ConfigProblemCode.MORE_THAN_ONE_PHOTO_FIELD),
            codes(withFields(def("photos2", FieldType.PHOTO)))
        )
        assertEquals(
            setOf(ConfigProblemCode.MORE_THAN_ONE_AUDIO_FIELD),
            codes(withFields(def("voice2", FieldType.AUDIO)))
        )
        assertEquals(
            setOf(ConfigProblemCode.PHOTO_FIELD_WITHOUT_PHOTOS),
            codes(TestDomainConfig(photoPolicy = PhotoPolicy.NONE))
        )
        assertEquals(setOf(ConfigProblemCode.AUDIO_POLICY_MISSING), codes(TestDomainConfig(audioPolicy = null)))
        assertEquals(
            setOf(ConfigProblemCode.AUDIO_POLICY_WITHOUT_FIELD),
            codes(TestDomainConfig(fields = testFields.filter { it.type != FieldType.AUDIO }))
            // exportProfiles follow the fields, so no UNKNOWN_FIELD for the removed audio field.
        )
    }

    @Test
    fun phoneRegionAndExportProfiles() {
        assertEquals(
            setOf(ConfigProblemCode.INVALID_PHONE_REGION),
            codes(
                withFields(
                    def("p", FieldType.PHONE_E164).copy(constraints = FieldConstraints(phoneDefaultRegion = "de"))
                )
            )
        )
        assertEquals(
            setOf(ConfigProblemCode.MISSING_EXPORT_PROFILE),
            codes(TestDomainConfig(exportProfiles = emptyMap()))
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun photoPolicyRejectsMinAboveMax() {
        PhotoPolicy(minCount = 3, maxCount = 2)
    }

    @Test
    fun qrFieldsMustBeSensitive() {
        assertEquals(setOf(ConfigProblemCode.QR_NOT_SENSITIVE), codes(withFields(def("qr", FieldType.QR))))
        assertTrue(codes(withFields(def("qr", FieldType.QR).copy(sensitive = true))).isEmpty())
    }

    @Test
    fun barcodeFormatsMustBeLinearAndOnlyOnBarcodeFields() {
        fun formats(type: FieldType, set: Set<ScanFormat>) =
            def("b", type).copy(constraints = FieldConstraints(barcodeFormats = set))
        assertTrue(codes(withFields(formats(FieldType.BARCODE, setOf(ScanFormat.EAN_13)))).isEmpty())
        assertTrue(codes(withFields(def("b", FieldType.BARCODE))).isEmpty())
        listOf(
            formats(FieldType.BARCODE, emptySet()),
            formats(FieldType.BARCODE, setOf(ScanFormat.QR)),
            formats(FieldType.TEXT, setOf(ScanFormat.EAN_13))
        ).forEach {
            assertEquals(setOf(ConfigProblemCode.INVALID_BARCODE_FORMATS), codes(withFields(it)))
        }
    }

    @Test
    fun domainColumnsMustNotCollideWithOtherColumns() {
        val clash = object : DomainExportColumn {
            override val column = ExportColumn("title", ColumnHeader.Label(label), CellType.Text)

            override fun cell(values: RecordValues): ExportCell = ExportCell.Empty
        }
        val profiles = profilesOf(testFields).mapValues { (_, p) -> p.copy(items = p.items + ExportItem.Domain(clash)) }
        assertEquals(
            setOf(ConfigProblemCode.DUPLICATE_EXPORT_COLUMN),
            codes(TestDomainConfig(exportProfiles = profiles))
        )
    }

    @Test
    fun theDomainsOwnSectionsAndSettingsAreChecked() {
        fun section(id: String) = DomainSection(id, label, IconRes(1))
        fun toggle(id: String) = DomainSetting.Toggle(id, label)
        fun choice(default: String, vararg keys: String) =
            DomainSetting.Choice("unit", label, keys.map { ChoiceOption(it, label) }, default)
        fun settings(vararg all: DomainSetting) = TestDomainConfig(settings = DomainSettings(label, all.toList()))

        val valid = settings(toggle("a"), choice("kg", "kg", "lb")).copy(sections = listOf(section("a"), section("b")))
        assertTrue(codes(valid).isEmpty())
        assertEquals(
            setOf(ConfigProblemCode.DUPLICATE_SECTION_ID),
            codes(TestDomainConfig(sections = listOf(section("a"), section("a"))))
        )
        assertEquals(
            setOf(ConfigProblemCode.INVALID_EXTENSION_ID),
            codes(TestDomainConfig(sections = listOf(section("My section"))))
        )
        assertEquals(setOf(ConfigProblemCode.DUPLICATE_SETTING_ID), codes(settings(toggle("a"), toggle("a"))))
        assertEquals(setOf(ConfigProblemCode.DUPLICATE_OPTION_KEY), codes(settings(choice("kg", "kg", "kg"))))
        assertEquals(setOf(ConfigProblemCode.SETTING_DEFAULT_NOT_AN_OPTION), codes(settings(choice("g", "kg"))))
    }
}
