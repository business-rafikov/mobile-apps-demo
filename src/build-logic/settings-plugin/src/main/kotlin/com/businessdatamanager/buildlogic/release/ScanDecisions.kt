package com.businessdatamanager.buildlogic.release

/** The user's decision on a finding, with the reason. */
data class ScanDecision(val decision: String, val reason: String)

/**
 * The user's decisions for one release (claude/main/scanning.md, *Findings*): a first line `release | <version>`, then
 * `<finding> | <decision> | <reason>` per line; empty lines and lines starting with `#` are ignored.
 */
class ScanDecisions private constructor(private val byFinding: Map<String, ScanDecision>) {
    /** The decision on [finding]; `null` = undecided, also when it does not fit the scan or has no reason. */
    fun of(finding: ScanFinding): ScanDecision? =
        byFinding[finding.id]?.takeIf { it.decision in finding.scan.decisions && it.reason.isNotBlank() }

    companion object {
        /** Decisions of another release count for nothing: every release reports its findings again. */
        fun parse(text: String, release: String): ScanDecisions {
            val rows = text.lines().filter { it.isNotBlank() && !it.startsWith("#") }
                .map { line -> line.split("|", limit = COLUMNS).map(String::trim) }
            if (rows.firstOrNull() != listOf(RELEASE, release)) return ScanDecisions(emptyMap())
            return ScanDecisions(
                rows.drop(1).filter { it.size == COLUMNS }.associate { (id, decision, reason) ->
                    id to ScanDecision(decision, reason)
                },
            )
        }

        /** A decisions file for [release] in which the user's decision on each of [undecided] is still to be filled in. */
        fun template(release: String, undecided: List<ScanFinding>): String = buildString {
            appendLine("$RELEASE | $release")
            undecided.groupBy { it.scan }.forEach { (scan, findings) ->
                appendLine("# ${scan.title}: ${scan.decisions.joinToString(" or ")}, then the reason")
                findings.forEach { appendLine("${it.id} |  | ") }
            }
        }

        private const val RELEASE = "release"
        private const val COLUMNS = 3
    }
}

/** What a scan record says about the build (claude/main/scanning.md, *Scan record*). */
data class ScannedRelease(
    val time: String,
    val versionName: String,
    val versionCode: Int,
    val domain: String,
    val branch: String,
    val commit: String,
    val hasUncommittedChanges: Boolean,
) {
    /** What the decisions are bound to. */
    val id: String get() = "$versionName ($versionCode)"
}

/** The scan record in Markdown. [commands]: each tool's version and the command that ran. */
fun scanRecord(
    release: ScannedRelease,
    commands: List<Pair<String, String>>,
    findings: List<ScanFinding>,
    decisions: ScanDecisions,
): String = buildString {
    appendLine("# Scan record ${release.id}")
    appendLine()
    appendLine("- Time: ${release.time}")
    appendLine("- Domain and branch: ${release.domain}, ${release.branch}")
    appendLine("- Commit: ${release.commit}" + if (release.hasUncommittedChanges) " with uncommitted changes" else "")
    commands.forEach { (version, command) -> appendLine("- $version: `$command`") }
    Scan.entries.forEach { scan ->
        val found = findings.filter { it.scan == scan }
        appendLine()
        appendLine("## ${scan.title}: ${found.size} findings")
        found.forEach { finding ->
            val decision = decisions.of(finding)?.let { "${it.decision}: ${it.reason}" } ?: "UNDECIDED"
            appendLine("- `${finding.id}`: ${finding.details}. Decision: $decision")
        }
    }
}
