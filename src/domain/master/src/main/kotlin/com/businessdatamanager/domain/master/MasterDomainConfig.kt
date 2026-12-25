package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.domain.AudioPolicy
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.FilterDefinition
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.domain.SortOption
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportItem
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.export.SummaryItem
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.domain.master.MasterFields.BARCODE
import com.businessdatamanager.domain.master.MasterFields.DESCRIPTION
import com.businessdatamanager.domain.master.MasterFields.ENABLED
import com.businessdatamanager.domain.master.MasterFields.PHONE
import com.businessdatamanager.domain.master.MasterFields.PHOTOS
import com.businessdatamanager.domain.master.MasterFields.RATE
import com.businessdatamanager.domain.master.MasterFields.REFERENCE_QR
import com.businessdatamanager.domain.master.MasterFields.TITLE
import com.businessdatamanager.domain.master.MasterFields.VOICE_NOTES
import java.math.BigDecimal
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes

/**
 * The master domain (`claude/domain/`, *Master domain*; items: `claude/domain/domain-db.md`), used to exercise all
 * common features. Never modified in domain branches.
 */
class MasterDomainConfig @Inject constructor() : DomainConfig {
    override val domainId: String = "master"

    override val fields: List<FieldDefinition> = listOf(
        field(TITLE, R.string.domain_fields_title_label, FieldType.TEXT, required = true)
            .copy(constraints = FieldConstraints(maxLength = TITLE_MAX_LENGTH)),
        field(DESCRIPTION, R.string.domain_fields_description_label, FieldType.MULTILINE)
            .copy(constraints = FieldConstraints(maxLength = DESCRIPTION_MAX_LENGTH), sensitive = true),
        field(RATE, R.string.domain_fields_rate_label, FieldType.PERCENT).copy(
            constraints = FieldConstraints(
                scale = RATE_SCALE,
                min = BigDecimal.ZERO,
                max = BigDecimal.valueOf(MAX_PERCENT)
            )
        ),
        field(ENABLED, R.string.domain_fields_enabled_label, FieldType.BOOLEAN),
        // Default region: the formatting locale's region.
        field(PHONE, R.string.domain_fields_phone_label, FieldType.PHONE_E164).copy(sensitive = true),
        field(PHOTOS, R.string.domain_fields_photos_label, FieldType.PHOTO),
        field(VOICE_NOTES, R.string.domain_fields_voice_notes_label, FieldType.AUDIO).copy(sensitive = true),
        // Stored as raw JSON only; master neither parses nor exports it (claude/features/scanned-codes.md, *QR*).
        field(REFERENCE_QR, R.string.domain_fields_reference_qr_label, FieldType.QR).copy(sensitive = true),
        // Any linear format; exported as text and format columns (claude/features/scanned-codes.md, *Stored value*).
        field(BARCODE, R.string.domain_fields_barcode_label, FieldType.BARCODE)
    )

    override val calculations: List<Calculation> = emptyList()

    override val exportProfiles: Map<ExportFormat, ExportProfile> = ExportFormat.entries.associateWith {
        ExportProfile(items = fields.map { field -> ExportItem.Field(field.id) }, summary = SUMMARY)
    }

    /** The item's creation time. */
    override val retentionDateField: FieldId? = null

    override val photoPolicy = PhotoPolicy(minCount = 0, maxCount = MAX_PHOTOS)

    override val audioPolicy =
        AudioPolicy(minCount = 0, maxCount = MAX_CLIPS, maxClipDuration = MAX_CLIP_MINUTES.minutes)

    override val listFields: List<FieldId> = listOf(TITLE, ENABLED)

    /** Newest first is the default order; the ids are those of `MasterSort`. */
    override val sortOptions: List<SortOption> = listOf(
        SortOption("newest", TextRes(R.string.domain_list_sort_newest), fieldId = null, descending = true),
        SortOption("oldest", TextRes(R.string.domain_list_sort_oldest), fieldId = null, descending = false),
        SortOption("title", TextRes(R.string.domain_list_sort_title), fieldId = TITLE, descending = false)
    )

    override val filters: List<FilterDefinition> =
        listOf(FilterDefinition("enabled", TextRes(R.string.domain_fields_enabled_label), ENABLED))

    override val searchFields: List<FieldId> = listOf(TITLE, DESCRIPTION)

    private companion object {
        const val TITLE_MAX_LENGTH = 120
        const val DESCRIPTION_MAX_LENGTH = 10_000
        const val RATE_SCALE = 2
        const val MAX_PERCENT = 100L
        const val MAX_PHOTOS = 10
        const val MAX_CLIPS = 3
        const val MAX_CLIP_MINUTES = 2

        val SUMMARY = listOf(SummaryItem("record_count", TextRes(R.string.domain_export_summary_record_count)))

        fun field(id: FieldId, label: Int, type: FieldType, required: Boolean = false) =
            FieldDefinition(id = id, label = TextRes(label), type = type, required = required)
    }
}
