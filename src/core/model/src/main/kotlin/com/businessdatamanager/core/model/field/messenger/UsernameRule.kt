package com.businessdatamanager.core.model.field.messenger

/**
 * Validation rule for the username / ID of one messaging service. Rules are never stricter than the service
 * (`claude/main/field-types.md`, *Messenger contacts*).
 *
 * @property pattern the allowed characters and their positions, checked against the normalized identifier
 * @property forbidden extra conditions that make an otherwise matching identifier invalid
 */
class UsernameRule(
    val minLength: Int,
    val maxLength: Int,
    val pattern: Regex,
    val forbidden: List<(String) -> Boolean> = emptyList()
) {
    fun accepts(identifier: String): Boolean = identifier.length in minLength..maxLength &&
        pattern.matches(identifier) &&
        forbidden.none { it(identifier) }
}
