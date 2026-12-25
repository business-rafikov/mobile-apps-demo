package com.businessdatamanager.core.model.field

/** Stable technical key of a field (`claude/domain/`). Never shown to users, never translated. */
@JvmInline
value class FieldId(val value: String) {
    init {
        require(PATTERN.matches(value)) { "Invalid field id" }
    }

    override fun toString(): String = value

    private companion object {
        val PATTERN = Regex("[a-z][a-z0-9_]{0,63}")
    }
}
