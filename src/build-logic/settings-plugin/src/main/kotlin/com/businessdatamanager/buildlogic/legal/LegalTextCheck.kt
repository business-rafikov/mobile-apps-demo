package com.businessdatamanager.buildlogic.legal

import com.businessdatamanager.buildlogic.config.DomainProperties

/**
 * Checks the legal texts of a build (claude/main/legal-texts.md, *Build check*): placeholders with values, translations
 * of the current version, and every supported language either translated or marked as missing.
 */
object LegalTextCheck {
    /** Lists the languages whose texts are missing or not reviewed, relative to [LegalDocuments.SOURCE_DIR]. */
    const val MISSING_FILE = "missing_translations.md"

    private const val MARKER = "TODO(legal-translation)"
    private const val SOURCE_LANGUAGE = "en"
    private val PLACEHOLDER = Regex("""\[[A-Z][A-Z_]*]""")
    private val ENTRY = Regex("""(?m)^- `([^`]+)`: (.*)$""")

    /** Filled by the app at display time (`LegalTexts.placeholders`). */
    private const val APP_NAME = "[APP_NAME]"

    /** The domain property behind every other placeholder. */
    val PLACEHOLDER_KEYS = mapOf(
        "[COMPANY_NAME]" to DomainProperties.KEY_LEGAL_COMPANY_NAME,
        "[COMPANY_ADDRESS]" to "legalCompanyAddress",
        "[CONTACT_EMAIL]" to DomainProperties.KEY_SUPPORT_EMAIL,
        "[EFFECTIVE_DATE]" to "legalEffectiveDate",
        "[GOVERNING_LAW]" to "legalGoverningLaw",
        "[COURTS]" to "legalCourts",
        "[LIABILITY_CAP_AMOUNT]" to "legalLiabilityCap",
    )

    /** The languages of [MISSING_FILE]: the app shows them the English texts. */
    fun missing(text: String): Set<String> =
        ENTRY.findAll(text).filter { it.groupValues[2].trim() == MARKER }.map { it.groupValues[1] }.toSet()

    /**
     * @param texts language → document file name (without `.md`) → its text
     * @param missing the languages of [MISSING_FILE]
     * @param values the merged domain properties
     */
    fun check(
        texts: Map<String, Map<String, String>>,
        supported: List<String>,
        missing: Set<String>,
        values: Map<String, String>,
    ): List<String> {
        val shipped = (listOf(SOURCE_LANGUAGE) + supported).distinct().filter { it !in missing }
        val source = texts[SOURCE_LANGUAGE].orEmpty()
        return listOfNotNull("$SOURCE_LANGUAGE is the source and cannot be missing".takeIf { SOURCE_LANGUAGE in missing }) +
            shipped.flatMap { language ->
                val documents = texts[language].orEmpty()
                (source.keys - documents.keys).map {
                    "$language has no $it.md and no $MARKER entry in $MISSING_FILE"
                } + documents.flatMap { (name, text) ->
                    outdated("$language/$name.md", text, source[name]) + unfilled("$language/$name.md", text, values)
                }
            }
    }

    private fun outdated(file: String, text: String, source: String?): List<String> {
        val current = source?.let(LegalDocuments::version) ?: return emptyList()
        val own = LegalDocuments.version(text)
        return if (own == current) emptyList() else listOf("$file has version $own, the English text $current")
    }

    /** Only the shown text counts: the header comment names the placeholders, too. */
    private fun unfilled(file: String, text: String, values: Map<String, String>): List<String> =
        PLACEHOLDER.findAll(LegalDocuments.strip(text)).map { it.value }.distinct().filter { it != APP_NAME }
            .mapNotNull { placeholder ->
                val key = PLACEHOLDER_KEYS[placeholder]
                when {
                    key == null -> "$file uses the unknown placeholder $placeholder"
                    values[key].isNullOrBlank() -> "$file: $placeholder has no value ($key)"
                    else -> null
                }
            }.toList()
}
