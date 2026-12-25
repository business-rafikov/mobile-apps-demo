package com.businessdatamanager.buildlogic.release

import groovy.json.JsonSlurper

/** A tool of the release scans; the user installs it, the build never does (claude/main/scanning.md, *Tools*). */
enum class ScanTool(val title: String, val command: String, val majorVersion: Int?, val installation: String) {
    OSV_SCANNER("OSV-Scanner", "osv-scanner", 2, "https://google.github.io/osv-scanner/installation/"),
    SCANCODE("ScanCode Toolkit", "scancode", null, "https://scancode-toolkit.readthedocs.io/");

    /** Why the tool with this output of `--version` cannot be used; `null` = it can. No output = not installed. */
    fun problem(versionOutput: String?): String? {
        if (versionOutput == null) return "$title is missing: install it as described at $installation"
        val major = VERSION.find(versionOutput)?.groupValues?.get(1)?.toInt()
        return when {
            major == null -> "$title does not tell its version (`$command --version`)"

            majorVersion != null && major != majorVersion ->
                "$title has version $major, but the commands in claude/main/scanning.md are for version $majorVersion"

            else -> null
        }
    }

    private companion object {
        val VERSION = Regex("""(\d+)\.\d+""")
    }
}

/**
 * Something the user decides before a release.
 *
 * @property id names the finding in the decisions file: the same finding has the same ID in every run
 */
data class ScanFinding(val id: String, val scan: Scan, val details: String)

/** The scans, with the decisions the user can take on their findings (claude/main/scanning.md, *Findings*). */
enum class Scan(val title: String, val decisions: Set<String>) {
    VULNERABILITIES("Vulnerability scan", setOf("accept")),
    LICENCES("Licence and copyright texts", setOf("source", "false-positive")),
    SNIPPETS("Snippet matching", setOf("accept")),
}

/** Reads the raw results of the scans. An unexpected result fails instead of looking like "nothing found". */
object ScanResults {
    /** Snippet matching has no approval, so every release needs the user's decision to go without it. */
    val SNIPPETS_NOT_RUN = ScanFinding(
        "snippets:not-run",
        Scan.SNIPPETS,
        "not run: the tool needs the user's approval first (claude/main/scanning.md, *Provenance scan*)",
    )

    /** The JSON of `osv-scanner scan source --format json`; [shipped] = `group:module` of the release's libraries. */
    fun vulnerabilities(json: String, shipped: Set<String>): List<ScanFinding> =
        root(json, "results").flatMap { it.children("packages") }.flatMap { entry ->
            val pkg = entry["package"] as? Map<*, *> ?: error("unexpected scan result: no package")
            val name = pkg.text("name")
            entry.children("vulnerabilities").map { found ->
                val id = found.text("id")
                val severity = entry.children("groups").firstOrNull { id in (it["ids"] as? List<*>).orEmpty() }
                    ?.get("max_severity")?.toString().orEmpty().ifEmpty { "unknown" }
                val fixed = found.children("affected")
                    .filter { (it["package"] as? Map<*, *>)?.get("name") == name }
                    .flatMap { it.children("ranges") }.flatMap { it.children("events") }.mapNotNull { it["fixed"] }
                ScanFinding(
                    "vulnerability:$name:${pkg.text("version")}:$id",
                    Scan.VULNERABILITIES,
                    "severity $severity; fixed in ${fixed.distinct().joinToString().ifEmpty { "no version" }}; " +
                        (if (name in shipped) "ships in the app" else "build only") +
                        found["summary"]?.let { "; $it" }.orEmpty(),
                )
            }
        }.distinctBy { it.id }.sortedBy { it.id }

    /** The JSON of `scancode --license --copyright`: one finding per licence and per copyright notice of a file. */
    fun licences(json: String): List<ScanFinding> = root(json, "files").flatMap { file ->
        val path = file.text("path")
        val errors = (file["scan_errors"] as? List<*>).orEmpty()
        check(errors.isEmpty()) { "ScanCode could not read $path" }
        val licence = file["detected_license_expression"]?.let { "licence $it" }
        val copyrights = file.children("copyrights").map { it.text("copyright") }
        (listOfNotNull(licence) + copyrights).map { ScanFinding("$path:${it.oneLine()}", Scan.LICENCES, it.oneLine()) }
    }.distinctBy { it.id }.sortedBy { it.id }

    private fun root(json: String, list: String): List<Map<*, *>> {
        val root = JsonSlurper().parseText(json) as? Map<*, *>
        check(root?.get(list) is List<*>) { "unexpected scan result: no \"$list\"" }
        return root!!.children(list)
    }

    private fun Map<*, *>.children(name: String): List<Map<*, *>> =
        (this[name] as? List<*>).orEmpty().map { it as? Map<*, *> ?: error("unexpected scan result: $name") }

    private fun Map<*, *>.text(name: String): String =
        this[name] as? String ?: error("unexpected scan result: no \"$name\"")

    /** `|` separates the columns of the decisions file. */
    private fun String.oneLine() = replace(Regex("""[\s|]+"""), " ").trim()
}
