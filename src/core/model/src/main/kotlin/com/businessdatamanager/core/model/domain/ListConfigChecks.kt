package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.field.FieldType

/** The record list's filter and search controls support only these types (`claude/features/records.md`). */
internal object ListConfigChecks {
    private val FILTER_TYPES = setOf(FieldType.BOOLEAN, FieldType.CHOICE)
    private val SEARCH_TYPES = setOf(FieldType.TEXT, FieldType.MULTILINE, FieldType.EMAIL)

    /** Unknown fields are reported by the reference check, not here. */
    fun problems(config: DomainConfig): List<ConfigProblem> {
        val byId = config.fields.associateBy { it.id }
        val filters = config.filters
            .filter { byId[it.fieldId]?.type.let { type -> type != null && type !in FILTER_TYPES } }
            .map { ConfigProblem(ConfigProblemCode.FILTER_FIELD_NOT_CHOICE_OR_BOOLEAN, it.id) }
        val search = config.searchFields
            .filter { byId[it]?.type.let { type -> type != null && type !in SEARCH_TYPES } }
            .map { ConfigProblem(ConfigProblemCode.SEARCH_FIELD_NOT_TEXT, it.value) }
        return filters + search
    }
}
