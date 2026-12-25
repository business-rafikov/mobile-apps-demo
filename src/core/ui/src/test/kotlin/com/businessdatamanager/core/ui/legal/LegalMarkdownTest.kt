package com.businessdatamanager.core.ui.legal

import com.businessdatamanager.core.ui.legal.LegalBlock.Heading
import com.businessdatamanager.core.ui.legal.LegalBlock.ListItem
import com.businessdatamanager.core.ui.legal.LegalBlock.Paragraph
import com.businessdatamanager.core.ui.legal.LegalBlock.Table
import org.junit.Assert.assertEquals
import org.junit.Test

class LegalMarkdownTest {
    private fun plain(text: String) = listOf(LegalSpan(text))

    @Test
    fun parsesHeadingsParagraphsAndBold() {
        val blocks = LegalMarkdown.parse("# Title\n\nFirst line\nwrapped **bold** end.\n\n## 1. Section\n")
        assertEquals(
            listOf(
                Heading(1, plain("Title")),
                Paragraph(
                    listOf(listOf(LegalSpan("First line wrapped "), LegalSpan("bold", bold = true), LegalSpan(" end.")))
                ),
                Heading(2, plain("1. Section"))
            ),
            blocks
        )
    }

    @Test
    fun boldLabelLinesStayOnTheirOwnLine() {
        val blocks = LegalMarkdown.parse("**App:** [APP_NAME]\n**Contact:** [CONTACT_EMAIL]\n")
        val paragraph = blocks.single() as Paragraph
        assertEquals(2, paragraph.lines.size)
    }

    @Test
    fun parsesNestedListsWithWrappedLines() {
        val blocks = LegalMarkdown.parse("- one\n  continued\n  - nested\n    more\n- two\nAfter\n")
        assertEquals(
            listOf(
                ListItem(0, plain("one continued")),
                ListItem(1, plain("nested more")),
                ListItem(0, plain("two")),
                Paragraph(listOf(plain("After")))
            ),
            blocks
        )
    }

    @Test
    fun parsesTablesWithoutTheSeparatorRow() {
        val blocks = LegalMarkdown.parse("| Data | Where |\n|---|:---:|\n| Photos | **device** |\n")
        assertEquals(
            listOf(
                Table(
                    listOf(plain("Data"), plain("Where")),
                    listOf(listOf(plain("Photos"), listOf(LegalSpan("device", bold = true))))
                )
            ),
            blocks
        )
    }

    @Test
    fun placeholderValuesAreInsertedAsPlainText() {
        val blocks = LegalMarkdown.parse(
            "By [COMPANY_NAME] and [UNKNOWN].",
            mapOf("[COMPANY_NAME]" to "**Sample** Ltd")
        )
        assertEquals(listOf(Paragraph(listOf(plain("By **Sample** Ltd and [UNKNOWN].")))), blocks)
    }
}
