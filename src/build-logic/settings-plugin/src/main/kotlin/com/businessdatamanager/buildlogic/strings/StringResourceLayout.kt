package com.businessdatamanager.buildlogic.strings

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * String-file layout rules of claude/main/localization.md §4. Returns one message per violation:
 * - string resources exist only in `core/l10n/`, `domain/<id>/` and the branding layers (`branding/`,
 *   `domain/<id>/branding/`)
 * - every file is `strings_<topic>.xml` with a listed topic, and every key starts with that topic
 * - each `values-<qualifier>/` folder has the same string files as `values/` (not for branding layers: a layer may
 *   override single values; lint checks the merged result)
 * - translations use the same placeholders as the English source
 */
object StringResourceLayout {
    /** claude/main/localization.md §4.2, common topics. Keep in sync with the table there. */
    val COMMON_TOPICS = setOf(
        "common", "home", "onboarding", "capture", "form", "records", "contacts", "tasks", "locations", "categories", "calculation",
        "export", "sharing", "settings", "security", "data", "notifications", "errors", "about", "legal", "languages",
    )

    /** claude/main/localization.md §4.2, domain topics (`strings_domain_<topic>.xml`). */
    val DOMAIN_TOPICS = setOf("fields", "choices", "calculations", "validation", "list", "export", "settings")

    private val SKIPPED_DIRS = setOf("build", ".gradle", ".idea", ".git", ".kotlin")
    private val STRING_ELEMENTS = setOf("string", "plurals", "string-array")
    private val PLACEHOLDER = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]")

    private enum class Owner { COMMON, DOMAIN, BRANDING }

    private val BRANDING_LAYER = Regex("domain/[a-z0-9]+/branding/res")

    private class StringFile(val file: File, val keys: Map<String, List<String>>)

    fun check(root: File): List<String> {
        val problems = mutableListOf<String>()
        val filesByResDir = stringFiles(root).groupBy { it.file.parentFile.parentFile }

        for ((resDir, files) in filesByResDir.toSortedMap()) {
            val relativeResDir = resDir.relativeTo(root).invariantSeparatorsPath
            val owner = ownerOf(relativeResDir)
            if (owner == null) {
                files.forEach {
                    problems += "${it.path(root)}: string resources are only allowed in core/l10n/, domain/<id>/ " +
                        "and the branding layers"
                }
                continue
            }
            files.forEach { problems += checkFile(it, owner, root) }
            if (owner != Owner.BRANDING) problems += checkTranslations(files, root)
        }
        return problems
    }

    private fun stringFiles(root: File): List<StringFile> = root.walkTopDown()
        .onEnter { it == root || it.name !in SKIPPED_DIRS }
        .filter { it.isFile && it.extension == "xml" && it.parentFile.name.startsWith("values") }
        .filter { it.parentFile.parentFile.name == "res" }
        .mapNotNull { file -> parseKeys(file).takeIf { it.isNotEmpty() }?.let { StringFile(file, it) } }
        .toList()

    private fun parseKeys(file: File): Map<String, List<String>> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val children = document.documentElement.childNodes
        return (0 until children.length).map(children::item).filterIsInstance<Element>()
            .filter { it.tagName in STRING_ELEMENTS }
            .associate { element -> element.getAttribute("name") to placeholdersOf(element) }
    }

    /** Sorted placeholders of a string, or of the `other` item of plurals and every item of an array. */
    private fun placeholdersOf(element: Element): List<String> {
        val text = when (element.tagName) {
            "plurals" -> element.childElements().firstOrNull { it.getAttribute("quantity") == "other" }?.textContent
            "string-array" -> element.childElements().joinToString("\n") { it.textContent }
            else -> element.textContent
        }.orEmpty().replace("%%", "")
        return PLACEHOLDER.findAll(text).map { it.value }.sorted().toList()
    }

    private fun Element.childElements(): List<Element> =
        (0 until childNodes.length).map(childNodes::item).filterIsInstance<Element>()

    private fun ownerOf(resDir: String): Owner? = when {
        resDir == "core/l10n/src/main/res" -> Owner.COMMON
        resDir == "branding/res" || BRANDING_LAYER.matches(resDir) -> Owner.BRANDING
        Regex("domain/[a-z0-9]+/src/main/res").matches(resDir) -> Owner.DOMAIN
        else -> null
    }

    private fun checkFile(file: StringFile, owner: Owner, root: File): List<String> {
        val name = file.file.name
        val topicPrefix: String? = when (owner) {
            Owner.COMMON -> name.topic("strings_")?.takeIf { it in COMMON_TOPICS }?.let { "${it}_" }
            Owner.DOMAIN -> name.topic("strings_domain_")?.takeIf { it in DOMAIN_TOPICS }?.let { "domain_${it}_" }
            Owner.BRANDING -> "branding_".takeIf { name == "strings_branding.xml" }
        }
        if (topicPrefix == null) {
            return listOf(
                "${file.path(root)}: file name is not strings_<topic>.xml with a topic listed in " +
                    "claude/main/localization.md §4.2",
            )
        }
        return file.keys.keys.filterNot { it.startsWith(topicPrefix) }
            .map { "${file.path(root)}: key '$it' must start with '$topicPrefix'" }
    }

    private fun checkTranslations(files: List<StringFile>, root: File): List<String> {
        val problems = mutableListOf<String>()
        val byFolder = files.groupBy { it.file.parentFile.name }
        val source = byFolder["values"].orEmpty().associateBy { it.file.name }
        for ((folder, translated) in byFolder.toSortedMap()) {
            if (folder == "values") continue
            val names = translated.map { it.file.name }.toSet()
            (source.keys - names).sorted().forEach { problems += "${translated.first().file.parentFile.relativeTo(root).invariantSeparatorsPath}: missing $it" }
            for (file in translated) {
                val sourceFile = source[file.file.name]
                if (sourceFile == null) {
                    problems += "${file.path(root)}: no such file in values/"
                    continue
                }
                for ((key, placeholders) in file.keys) {
                    val expected = sourceFile.keys[key]
                    when {
                        expected == null -> problems += "${file.path(root)}: key '$key' is not in values/${file.file.name}"
                        expected != placeholders ->
                            problems += "${file.path(root)}: key '$key' has placeholders $placeholders, expected $expected"
                    }
                }
            }
        }
        return problems
    }

    private fun String.topic(prefix: String): String? =
        takeIf { it.startsWith(prefix) && it.endsWith(".xml") }?.removePrefix(prefix)?.removeSuffix(".xml")

    private fun StringFile.path(root: File) = file.relativeTo(root).invariantSeparatorsPath
}
