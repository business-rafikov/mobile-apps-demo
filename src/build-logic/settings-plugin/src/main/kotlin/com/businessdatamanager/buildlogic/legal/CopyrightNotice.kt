package com.businessdatamanager.buildlogic.legal

import com.businessdatamanager.buildlogic.config.DomainProperties

/**
 * Fills the committed `COPYRIGHT` template with the publisher's details from the merged domain properties
 * (claude/main/architecture.md, *Copyright notice*). The filled copy is a build output and is never committed.
 */
object CopyrightNotice {
    const val TEMPLATE_FILE = "COPYRIGHT"

    /** Domain properties keys that the template's placeholders need. */
    val KEYS = listOf(DomainProperties.KEY_LEGAL_COMPANY_NAME, DomainProperties.KEY_SUPPORT_EMAIL)

    private val PLACEHOLDER = Regex("""\[[A-Z_]+]""")

    fun fill(template: String, values: Map<String, String>, year: Int): String {
        val substitutions = mapOf(
            "[YEAR]" to year.toString(),
            "[COMPANY_NAME]" to values[DomainProperties.KEY_LEGAL_COMPANY_NAME],
            "[CONTACT_EMAIL]" to values[DomainProperties.KEY_SUPPORT_EMAIL],
        )
        val problems = PLACEHOLDER.findAll(template).map { it.value }.distinct().mapNotNull { placeholder ->
            when {
                placeholder !in substitutions -> "$TEMPLATE_FILE uses the unknown placeholder $placeholder"
                substitutions[placeholder].isNullOrBlank() -> "$TEMPLATE_FILE: $placeholder has no value"
                else -> null
            }
        }.toList()
        require(problems.isEmpty()) {
            problems.joinToString(separator = "\n  - ", prefix = "Cannot fill the copyright notice:\n  - ")
        }
        return PLACEHOLDER.replace(template) { substitutions.getValue(it.value).orEmpty() }
    }
}
