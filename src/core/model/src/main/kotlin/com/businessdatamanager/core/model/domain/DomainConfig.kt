package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.calc.Calculation
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.text.TextRes

/**
 * Contract every domain module implements and binds with Hilt (`claude/domain/`). Common code depends only
 * on this contract and the record store, never on a concrete domain module. The domain owns its models, database,
 * migrations and calculations (`claude/main/branches.md`). [DomainConfigChecker] verifies a configuration.
 */
interface DomainConfig {
    /** Stable technical identifier of the domain; never shown to users. */
    val domainId: String

    /** All fields, in form order. */
    val fields: List<FieldDefinition>

    val calculations: List<Calculation>

    /** One profile per supported export format. */
    val exportProfiles: Map<ExportFormat, ExportProfile>

    /** A `DATE` or `DATETIME` field that drives retention; `null` = the record's creation time. */
    val retentionDateField: FieldId?

    val photoPolicy: PhotoPolicy

    /** Required when the domain has an `AUDIO` field, otherwise `null`. */
    val audioPolicy: AudioPolicy?

    /** Fields shown in record list items, in order. */
    val listFields: List<FieldId>

    /** Sort orders the record list offers; the first is the default order (`RecordQuery.sortId` `null`). */
    val sortOptions: List<SortOption>

    /** Filters of the record list, each on a `BOOLEAN` or `CHOICE` field. */
    val filters: List<FilterDefinition>

    /** `TEXT`, `MULTILINE` or `EMAIL` fields the record search matches; empty = the list has no search. */
    val searchFields: List<FieldId>

    /**
     * The domain's own names of common sections in the UI (`claude/main/ui.md`, *Domain sections and names*), e.g.
     * Items as "Vehicles"; a section without an entry keeps its common name.
     */
    val sectionNames: Map<CommonSection, TextRes> get() = emptyMap()

    /** The domain's name of the New item button and of a new item's form, e.g. "New vehicle"; `null` = "New item". */
    val newItemName: TextRes? get() = null

    /** The domain's own sections of the main page, in order. */
    val sections: List<DomainSection> get() = emptyList()

    /** The domain's own section of the Settings page; `null` = none. */
    val settings: DomainSettings? get() = null
}
