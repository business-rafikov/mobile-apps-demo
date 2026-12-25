package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportItem
import com.businessdatamanager.core.model.export.FieldExportMapper
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.CurrencySource
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import java.util.Currency

/** A mistake in a [DomainConfig]. */
enum class ConfigProblemCode {
    DUPLICATE_FIELD_ID,
    DUPLICATE_CALCULATION_ID,
    DUPLICATE_OPTION_KEY,
    DUPLICATE_SORT_OR_FILTER_ID,
    CHOICE_WITHOUT_OPTIONS,
    MULTI_CHOICE_WITH_CURRENCIES,
    INVALID_CURRENCY_SOURCE,
    UNKNOWN_FIELD,
    UNKNOWN_CALCULATION,
    RETENTION_FIELD_NOT_DATE,
    MORE_THAN_ONE_PHOTO_FIELD,
    MORE_THAN_ONE_AUDIO_FIELD,
    PHOTO_FIELD_WITHOUT_PHOTOS,
    AUDIO_POLICY_MISSING,
    AUDIO_POLICY_WITHOUT_FIELD,
    INVALID_PHONE_REGION,
    MISSING_EXPORT_PROFILE,
    DUPLICATE_EXPORT_COLUMN,
    QR_NOT_SENSITIVE,
    INVALID_BARCODE_FORMATS,
    FILTER_FIELD_NOT_CHOICE_OR_BOOLEAN,
    SEARCH_FIELD_NOT_TEXT,
    INVALID_EXTENSION_ID,
    DUPLICATE_SECTION_ID,
    DUPLICATE_SETTING_ID,
    SETTING_DEFAULT_NOT_AN_OPTION
}

/** @property subject the field, calculation or other ID the problem is about */
data class ConfigProblem(val code: ConfigProblemCode, val subject: String)

/**
 * Checks a [DomainConfig] for mistakes the type system cannot catch (`claude/domain/`). Every domain runs it
 * in a unit test.
 */
object DomainConfigChecker {
    fun check(config: DomainConfig): List<ConfigProblem> =
        duplicates(config) + fieldProblems(config) + references(config) + mediaProblems(config) +
            exportProblems(config) + ListConfigChecks.problems(config) + ExtensionChecks.problems(config)

    /** Throws [IllegalStateException] listing every problem. */
    fun requireValid(config: DomainConfig) {
        val problems = check(config)
        check(problems.isEmpty()) { "Invalid DomainConfig '${config.domainId}': $problems" }
    }

    private fun duplicates(config: DomainConfig): List<ConfigProblem> =
        dupes(config.fields.map { it.id.value }, ConfigProblemCode.DUPLICATE_FIELD_ID) +
            dupes(config.calculations.map { it.id.value }, ConfigProblemCode.DUPLICATE_CALCULATION_ID) +
            dupes(config.sortOptions.map { it.id }, ConfigProblemCode.DUPLICATE_SORT_OR_FILTER_ID) +
            dupes(config.filters.map { it.id }, ConfigProblemCode.DUPLICATE_SORT_OR_FILTER_ID) +
            config.fields.flatMap { field ->
                val keys = (field.options as? ChoiceOptions.Declared)?.options?.map { it.key }.orEmpty()
                dupes(keys, ConfigProblemCode.DUPLICATE_OPTION_KEY).map {
                    it.copy(subject = "${field.id}.${it.subject}")
                }
            }

    private fun fieldProblems(config: DomainConfig): List<ConfigProblem> {
        val byId = config.fields.associateBy { it.id }
        return config.fields.flatMap { field ->
            buildList {
                choiceProblem(field)?.let { add(ConfigProblem(it, field.id.value)) }
                if (field.type ==
                    FieldType.MONEY
                ) {
                    moneyProblem(field, byId)?.let { add(ConfigProblem(it, field.id.value)) }
                }
                val region = field.constraints.phoneDefaultRegion
                if (region != null && !REGION.matches(region)) {
                    add(ConfigProblem(ConfigProblemCode.INVALID_PHONE_REGION, field.id.value))
                }
                // barcodeFormats only on BARCODE fields, and then a non-empty set of linear formats.
                val formats = field.constraints.barcodeFormats
                val formatsValid = formats == null ||
                    (field.type == FieldType.BARCODE && formats.isNotEmpty() && formats.all { it.isLinear })
                if (!formatsValid) add(ConfigProblem(ConfigProblemCode.INVALID_BARCODE_FORMATS, field.id.value))
            }
        }
    }

    private fun choiceProblem(field: FieldDefinition): ConfigProblemCode? {
        val isChoice = field.type == FieldType.CHOICE || field.type == FieldType.MULTI_CHOICE
        val options = field.options
        return when {
            !isChoice -> null

            options == null || (options is ChoiceOptions.Declared && options.options.isEmpty()) ->
                ConfigProblemCode.CHOICE_WITHOUT_OPTIONS

            field.type == FieldType.MULTI_CHOICE && options == ChoiceOptions.Currencies ->
                ConfigProblemCode.MULTI_CHOICE_WITH_CURRENCIES

            else -> null
        }
    }

    private fun moneyProblem(field: FieldDefinition, byId: Map<FieldId, FieldDefinition>): ConfigProblemCode? =
        when (val source = field.currency) {
            // The app currency (claude/data/common-db.md).
            null -> null

            is CurrencySource.Fixed ->
                ConfigProblemCode.INVALID_CURRENCY_SOURCE.takeIf {
                    runCatching { Currency.getInstance(source.isoCode) }.isFailure
                }

            is CurrencySource.FromField -> {
                val target = byId[source.fieldId]
                ConfigProblemCode.INVALID_CURRENCY_SOURCE.takeUnless {
                    target?.type == FieldType.CHOICE && target.options == ChoiceOptions.Currencies
                }
            }
        }

    private fun references(config: DomainConfig): List<ConfigProblem> {
        val fieldIds = config.fields.map { it.id }.toSet()
        val calcIds = config.calculations.map { it.id }.toSet()
        val referenced = config.calculations.flatMap { it.inputs } +
            config.listFields +
            config.sortOptions.mapNotNull { it.fieldId } +
            config.filters.map { it.fieldId } +
            config.searchFields +
            listOfNotNull(config.retentionDateField) +
            config.exportProfiles.values.flatMap { p -> p.items.filterIsInstance<ExportItem.Field>().map { it.id } }
        val referencedCalcs = config.exportProfiles.values
            .flatMap { p -> p.items.filterIsInstance<ExportItem.Calc>().map { it.id } }
        val retention = config.retentionDateField?.let { id -> config.fields.firstOrNull { it.id == id } }
        return referenced.filter { it !in fieldIds }.distinct()
            .map { ConfigProblem(ConfigProblemCode.UNKNOWN_FIELD, it.value) } +
            referencedCalcs.filter { it !in calcIds }.distinct()
                .map { ConfigProblem(ConfigProblemCode.UNKNOWN_CALCULATION, it.value) } +
            listOfNotNull(
                retention?.takeIf { it.type != FieldType.DATE && it.type != FieldType.DATETIME }
                    ?.let { ConfigProblem(ConfigProblemCode.RETENTION_FIELD_NOT_DATE, it.id.value) }
            )
    }

    private fun mediaProblems(config: DomainConfig): List<ConfigProblem> {
        val photoFields = config.fields.filter { it.type == FieldType.PHOTO }
        val audioFields = config.fields.filter { it.type == FieldType.AUDIO }
        return listOfNotNull(
            problemIf(photoFields.size > 1, ConfigProblemCode.MORE_THAN_ONE_PHOTO_FIELD, "photo"),
            problemIf(audioFields.size > 1, ConfigProblemCode.MORE_THAN_ONE_AUDIO_FIELD, "audio"),
            problemIf(
                photoFields.isNotEmpty() && config.photoPolicy.maxCount == 0,
                ConfigProblemCode.PHOTO_FIELD_WITHOUT_PHOTOS,
                "photoPolicy"
            ),
            problemIf(
                audioFields.isNotEmpty() && config.audioPolicy == null,
                ConfigProblemCode.AUDIO_POLICY_MISSING,
                "audioPolicy"
            ),
            problemIf(
                audioFields.isEmpty() && config.audioPolicy != null,
                ConfigProblemCode.AUDIO_POLICY_WITHOUT_FIELD,
                "audioPolicy"
            )
        )
    }

    private fun exportProblems(config: DomainConfig): List<ConfigProblem> {
        val missing = ExportFormat.entries
            .filter { it !in config.exportProfiles }
            .map { ConfigProblem(ConfigProblemCode.MISSING_EXPORT_PROFILE, it.name) }
        val fieldsById = config.fields.associateBy { it.id }
        val columnKeys = config.exportProfiles.values.flatMap { profile ->
            val keys = profile.items.flatMap { item ->
                when (item) {
                    is ExportItem.Field -> fieldsById[item.id]?.let {
                        FieldExportMapper.columns(it)
                    }.orEmpty().map { it.key }

                    is ExportItem.Calc -> listOf(item.id.value)

                    is ExportItem.Domain -> listOf(item.column.column.key)
                }
            }
            dupes(keys, ConfigProblemCode.DUPLICATE_EXPORT_COLUMN)
        }
        // QR content may hold secrets such as Wi-Fi passwords or payment data (claude/features/scanned-codes.md, *QR*).
        val qr = config.fields
            .filter { it.type == FieldType.QR && !it.sensitive }
            .map { ConfigProblem(ConfigProblemCode.QR_NOT_SENSITIVE, it.id.value) }
        return missing + columnKeys.distinct() + qr
    }

    private fun problemIf(condition: Boolean, code: ConfigProblemCode, subject: String) =
        if (condition) ConfigProblem(code, subject) else null

    private fun dupes(ids: List<String>, code: ConfigProblemCode): List<ConfigProblem> =
        ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.map { ConfigProblem(code, it) }

    private val REGION = Regex("[A-Z]{2}")
}
