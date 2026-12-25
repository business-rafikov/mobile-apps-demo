package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.PhoneRegion
import com.businessdatamanager.core.model.field.RecordValidator
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.SearchFolding
import com.businessdatamanager.domain.master.MasterFields.BARCODE
import com.businessdatamanager.domain.master.MasterFields.DESCRIPTION
import com.businessdatamanager.domain.master.MasterFields.ENABLED
import com.businessdatamanager.domain.master.MasterFields.PHONE
import com.businessdatamanager.domain.master.MasterFields.RATE
import com.businessdatamanager.domain.master.MasterFields.REFERENCE_QR
import com.businessdatamanager.domain.master.MasterFields.TITLE
import com.businessdatamanager.domain.master.db.ItemEntity
import java.math.BigDecimal

/**
 * Converts between [ItemEntity] and the generic [Record] at the record-store boundary, and checks every record before
 * it is written (`claude/domain/domain-db.md`, *Master domain columns*). Error messages name fields and error codes
 * only, never values (`claude/main/privacy-legal.md`, *Logging*).
 */
internal class MasterItems(private val config: DomainConfig, private val collation: TitleCollation) {
    private val validator = RecordValidator(StoredPhoneSyntax)
    private val storedFields: Set<FieldId> = config.fields.filter { it.type.storesValue }.map { it.id }.toSet()

    /** @throws IllegalArgumentException when the record breaks a rule of its fields */
    fun toEntity(record: Record): ItemEntity {
        val unknown = record.values.keys - storedFields
        require(unknown.isEmpty()) { "Unknown fields: ${unknown.map { it.value }}" }
        val errors = validator.validate(config.fields, record.values, NO_REGION, appCurrency = null)
        require(errors.isEmpty()) { "Invalid item: ${errors.map { (id, codes) -> "${id.value}=$codes" }}" }
        val values = record.values
        val title = (values.getValue(TITLE) as FieldValue.Text).value
        val description = (values[DESCRIPTION] as FieldValue.Text?)?.value
        return ItemEntity(
            id = record.id.value,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt,
            title = title,
            description = description,
            rate = (values[RATE] as FieldValue.Decimal?)?.value?.toPlainString(),
            enabled = (values[ENABLED] as FieldValue.Bool?)?.value,
            phone = (values[PHONE] as FieldValue.Phone?)?.value,
            referenceQr = (values[REFERENCE_QR] as FieldValue.Scan?)?.let(ScanJson::encode),
            barcode = (values[BARCODE] as FieldValue.Scan?)?.let(ScanJson::encode),
            titleCollation = collation.key(title),
            titleCollationLocale = collation.tag,
            titleSearch = SearchFolding.fold(title, foldDiacritics = false),
            titleSearchPlain = SearchFolding.fold(title, foldDiacritics = true),
            descriptionSearch = description?.let { SearchFolding.fold(it, foldDiacritics = false) },
            descriptionSearchPlain = description?.let { SearchFolding.fold(it, foldDiacritics = true) }
        )
    }

    /** @throws IllegalArgumentException when a stored or restored column cannot be read back */
    fun toRecord(entity: ItemEntity): Record {
        val values = buildMap {
            put(TITLE, FieldValue.Text.of(entity.title))
            entity.description?.let { put(DESCRIPTION, FieldValue.Text.of(it)) }
            entity.rate?.let { put(RATE, FieldValue.Decimal(decimal(it))) }
            entity.enabled?.let { put(ENABLED, FieldValue.Bool(it)) }
            entity.phone?.let { put(PHONE, FieldValue.Phone(it)) }
            entity.referenceQr?.let { put(REFERENCE_QR, scan(it, REFERENCE_QR)) }
            entity.barcode?.let { put(BARCODE, scan(it, BARCODE)) }
        }
        return Record(RecordId(entity.id), values, entity.createdAt, entity.updatedAt)
    }

    private fun decimal(text: String): BigDecimal =
        requireNotNull(text.toBigDecimalOrNull()) { "Invalid number in ${RATE.value}" }

    private fun scan(json: String, field: FieldId): FieldValue.Scan =
        requireNotNull(ScanJson.decode(json)) { "Invalid scanned code in ${field.value}" }

    /**
     * Checks only the stored E.164 syntax. Whether a number is valid for its region is checked by the form with
     * libphonenumber before saving (`claude/main/field-types.md`, *Normalized phone numbers*).
     */
    private object StoredPhoneSyntax : PhoneNumbers {
        private val E164 = Regex("\\+[1-9][0-9]{1,14}")

        override fun toE164(input: String, defaultRegion: String): String? = input.takeIf { E164.matches(it) }

        override fun formatInternational(e164: String): String = e164

        // Only the form's phone input control uses these; stored values never need them.
        override fun supportedRegions(): List<PhoneRegion> = emptyList()

        override fun regionOf(e164: String): String? = null

        override fun withCallingCode(regionCode: String, nationalInput: String): String? = null
    }

    private companion object {
        /** Stored values are already E.164, so no default region is needed. */
        const val NO_REGION = "ZZ"
    }
}
