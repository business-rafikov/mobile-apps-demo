package com.businessdatamanager.core.ui.legal

/** A run of text, bold or regular. */
data class LegalSpan(val text: String, val bold: Boolean = false)

/** One line of formatted text. */
typealias LegalLine = List<LegalSpan>

/** A block of a legal document (claude/main/legal-texts.md, *Rendering in the app*). */
sealed interface LegalBlock {
    data class Heading(val level: Int, val text: LegalLine) : LegalBlock

    /** A paragraph; each line is shown on its own line. */
    data class Paragraph(val lines: List<LegalLine>) : LegalBlock

    /** A bullet list item; [level] 0 is the outermost list. */
    data class ListItem(val level: Int, val text: LegalLine) : LegalBlock

    data class Table(val header: List<LegalLine>, val rows: List<List<LegalLine>>) : LegalBlock
}

/**
 * Parses the limited Markdown of the legal texts: headings, paragraphs, bullet lists (nested by two spaces, wrapped
 * lines continue the item), tables and `**bold**`. Placeholders (`[APP_NAME]` …) are replaced in the parsed text, so a
 * value is always plain text and can never add formatting (claude/main/legal-texts.md, *Placeholders*). Lines are
 * wrapped in the source: a paragraph's lines are joined, except a line that starts with a bold label (`**App:**`),
 * which starts a new line.
 */
object LegalMarkdown {
    private val HEADING = Regex("""^(#{1,6})\s+(.*)$""")
    private val BULLET = Regex("""^( *)[-*]\s+(.*)$""")
    private val TABLE_SEPARATOR = Regex("""^\|[\s:|-]+\|$""")
    private val LABEL_LINE = Regex("""^\*\*[^*]+:\*\*""")
    private val PLACEHOLDER = Regex("""\[[A-Z_]+]""")

    fun parse(text: String, placeholders: Map<String, String> = emptyMap()): List<LegalBlock> {
        val parser = Parser { inline(it, placeholders) }
        text.lineSequence().forEach(parser::line)
        return parser.finish()
    }

    private fun inline(raw: String, placeholders: Map<String, String>): LegalLine =
        raw.split("**").mapIndexedNotNull { index, part ->
            val text = PLACEHOLDER.replace(part) { placeholders[it.value] ?: it.value }
            if (text.isEmpty()) null else LegalSpan(text, bold = index % 2 == 1)
        }

    private class Parser(private val inline: (String) -> LegalLine) {
        private val blocks = mutableListOf<LegalBlock>()
        private val paragraph = mutableListOf<String>()
        private var item: Pair<Int, String>? = null
        private val table = mutableListOf<String>()

        fun line(raw: String) {
            val line = raw.trimEnd()
            val heading = HEADING.find(line)
            val bullet = BULLET.find(line)
            when {
                line.isBlank() -> flush()

                line.startsWith("|") -> {
                    flushText()
                    table += line
                }

                heading != null -> {
                    flush()
                    blocks += LegalBlock.Heading(heading.groupValues[1].length, inline(heading.groupValues[2]))
                }

                bullet != null -> {
                    flush()
                    item = bullet.groupValues[1].length / 2 to bullet.groupValues[2]
                }

                item != null && line.startsWith(" ") ->
                    item =
                        item?.let { (level, text) -> level to "$text ${line.trim()}" }

                else -> {
                    flushItem()
                    flushTable()
                    paragraph += line.trim()
                }
            }
        }

        fun finish(): List<LegalBlock> {
            flush()
            return blocks
        }

        private fun flush() {
            flushText()
            flushTable()
        }

        private fun flushText() {
            flushItem()
            if (paragraph.isEmpty()) return
            val lines = mutableListOf<String>()
            paragraph.forEach { line ->
                if (lines.isEmpty() ||
                    LABEL_LINE.containsMatchIn(line)
                ) {
                    lines += line
                } else {
                    lines[lines.lastIndex] += " $line"
                }
            }
            blocks += LegalBlock.Paragraph(lines.map(inline))
            paragraph.clear()
        }

        private fun flushItem() {
            item?.let { (level, text) -> blocks += LegalBlock.ListItem(level, inline(text)) }
            item = null
        }

        private fun flushTable() {
            if (table.isEmpty()) return
            val rows = table.filterNot { TABLE_SEPARATOR.matches(it) }.map { row ->
                row.trim().removePrefix("|").removeSuffix("|").split("|").map { inline(it.trim()) }
            }
            blocks += LegalBlock.Table(rows.first(), rows.drop(1))
            table.clear()
        }
    }
}
