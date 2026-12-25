package com.businessdatamanager.buildlogic.decimals

import java.io.File

/**
 * Exact-decimal rule of claude/features/calculations.md (*Exact decimals*): money and exact quantities use
 * `BigDecimal`, never binary floating point. Without type resolution, the check bans floating point outright in the
 * modules that hold, calculate or export such values, and reports one message per violating line:
 * - the types `Double` and `Float`
 * - conversions `toDouble()`, `toFloat()` (and `…OrNull()`)
 * - floating-point literals (`0.5`, `1e3`, `2f`)
 *
 * Comments and string literals are ignored. A line with a justified exception carries the marker comment
 * `// decimal-safe: <reason>`.
 */
object DecimalSafety {
    /** Source roots checked, relative to the Gradle root; `*` matches one path segment (a domain id). */
    val CHECKED_ROOTS = listOf(
        "core/model/src/main",
        "core/data/src/main",
        "core/export/src/main",
        "domain/*/src/main"
    )

    const val MARKER = "decimal-safe:"

    private val RULES = listOf(
        Regex("\\b(Double|Float)\\b") to "floating-point type",
        Regex("\\.to(Double|Float)(OrNull)?\\(") to "conversion to floating point",
        Regex("(?<![\\w.])(\\d[\\d_]*\\.\\d[\\d_]*([eE][-+]?\\d+)?[fF]?|\\d[\\d_]*[eE][-+]?\\d+[fF]?|\\d[\\d_]*[fF])(?![\\w.])") to
            "floating-point literal"
    )

    private val TRIPLE_QUOTED = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL)
    private val BLOCK_COMMENT = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
    private val STRING = Regex("\"(\\\\.|[^\"\\\\\\n])*\"")
    private val CHAR = Regex("'(\\\\.|[^'\\\\\\n])'")
    private val LINE_COMMENT = Regex("//.*")

    fun check(root: File): List<String> = kotlinFiles(root).flatMap { file ->
        checkSource(file.readText()).map { "${file.relativeTo(root).invariantSeparatorsPath}:$it" }
    }

    /** `"<line>: <problem>"` per violation in one Kotlin source. */
    fun checkSource(source: String): List<String> {
        val original = source.lines()
        val code = stripCommentsAndStrings(source).lines()
        return code.flatMapIndexed { index, line ->
            if (original[index].contains(MARKER)) return@flatMapIndexed emptyList()
            RULES.filter { (regex, _) -> regex.containsMatchIn(line) }.map { (_, what) ->
                "${index + 1}: $what; money and exact quantities use BigDecimal (claude/features/calculations.md). " +
                    "Mark a justified exception with `// $MARKER <reason>`"
            }
        }
    }

    /** Kotlin source with comments and string literals replaced by blanks; line numbers stay the same. */
    fun stripCommentsAndStrings(source: String): String {
        fun blank(match: MatchResult) = match.value.replace(Regex("[^\\n]"), " ")
        return source
            .replace(TRIPLE_QUOTED, ::blank)
            .replace(BLOCK_COMMENT, ::blank)
            .replace(STRING, ::blank)
            .replace(CHAR, ::blank)
            .lines()
            .joinToString("\n") { it.replace(LINE_COMMENT, "") }
    }

    private fun kotlinFiles(root: File): List<File> = CHECKED_ROOTS.flatMap { pattern ->
        val (prefix, suffix) = pattern.split("/*/").let { if (it.size == 2) it[0] to it[1] else pattern to null }
        val bases = if (suffix == null) {
            listOf(root.resolve(prefix))
        } else {
            root.resolve(prefix).listFiles().orEmpty().filter { it.isDirectory }.map { it.resolve(suffix) }
        }
        bases.filter { it.isDirectory }.flatMap { base ->
            base.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }
    }.sortedBy { it.path }
}
