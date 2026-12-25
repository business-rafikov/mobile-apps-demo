package com.businessdatamanager.buildlogic.legal

/**
 * The legal texts in `claude/legal/<lang>/` as the app bundles them (claude/main/legal-texts.md): copied as assets
 * with their HTML comments removed, and versioned by the `Version: X.Y` line of their header comment.
 */
object LegalDocuments {
    /** Source folder, relative to the Gradle root (`src/`). */
    const val SOURCE_DIR = "claude/legal"

    /** Asset folder inside the APK: `legal/<lang>/<document>.md`. */
    const val ASSET_DIR = "legal"

    /** Document file names (without `.md`) and their keys in `LEGAL_DOCS_VERSION`, in that order. */
    val DOCUMENTS: Map<String, String> = linkedMapOf(
        "terms_of_use" to "terms",
        "privacy_policy" to "privacy",
        "domain_addendum" to "addendum",
    )

    /** Documents every build must have; the domain addendum is optional. */
    val REQUIRED = setOf("terms_of_use", "privacy_policy")

    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val VERSION = Regex("""Version:\s*(\d+)\.(\d+)""")

    /** The text shown in the app: without HTML comments (header, review notes) and leading blank lines. */
    fun strip(text: String): String = COMMENT.replace(text, "").trimStart()

    /** The `Version: X.Y` of the header comment, or `null` when there is none. */
    fun version(text: String): Version? {
        val header = COMMENT.find(text)?.value ?: return null
        val match = VERSION.find(header) ?: return null
        return Version(match.groupValues[1].toInt(), match.groupValues[2].toInt())
    }

    /**
     * `LEGAL_DOCS_VERSION`, e.g. `terms=1.0;privacy=1.0`: the highest version of each document over all languages.
     *
     * @param texts document file name (without `.md`) → its texts in every language
     */
    fun docsVersion(texts: Map<String, List<String>>): String {
        val problems = mutableListOf<String>()
        REQUIRED.filter { texts[it].isNullOrEmpty() }.forEach { problems += "$SOURCE_DIR has no $it.md" }
        val versions = DOCUMENTS.keys.filter { !texts[it].isNullOrEmpty() }.associateWith { name ->
            val found = texts.getValue(name).map(::version)
            if (null in found) problems += "a $name.md has no 'Version: X.Y' line in its header comment"
            found.filterNotNull().maxOrNull()
        }
        require(problems.isEmpty()) {
            problems.joinToString(separator = "\n  - ", prefix = "Invalid legal texts (claude/main/legal-texts.md):\n  - ")
        }
        return versions.entries.joinToString(";") { (name, version) -> "${DOCUMENTS.getValue(name)}=$version" }
    }

    data class Version(val major: Int, val minor: Int) : Comparable<Version> {
        override fun compareTo(other: Version): Int = compareValuesBy(this, other, Version::major, Version::minor)

        override fun toString(): String = "$major.$minor"
    }
}
