package com.businessdatamanager.core.ui.legal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * Shows a parsed legal document (claude/main/legal-texts.md, *Rendering in the app*). Follows the layout direction,
 * so RTL languages render right-to-left. A table is shown row by row as "header: value" lines, which stays readable on
 * narrow screens and at large font sizes.
 */
@Composable
fun LegalDocumentText(
    blocks: List<LegalBlock>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp)
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(blocks) { block -> LegalBlockText(block) }
    }
}

@Composable
private fun LegalBlockText(block: LegalBlock) {
    when (block) {
        is LegalBlock.Heading -> Text(
            text = block.text.annotated(),
            style = headingStyle(block.level),
            modifier = Modifier
                .padding(top = 8.dp)
                .semantics { heading() }
        )

        is LegalBlock.Paragraph -> Column {
            block.lines.forEach { Text(it.annotated(), style = MaterialTheme.typography.bodyMedium) }
        }

        is LegalBlock.ListItem -> Row(modifier = Modifier.padding(start = (BULLET_INDENT * block.level).dp)) {
            Text(BULLET, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            Text(block.text.annotated(), style = MaterialTheme.typography.bodyMedium)
        }

        is LegalBlock.Table -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            block.rows.forEach { row ->
                Column {
                    row.forEachIndexed { index, cell ->
                        val label = block.header.getOrNull(index).orEmpty()
                        Text(labelled(label, cell), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun headingStyle(level: Int): TextStyle = when (level) {
    1 -> MaterialTheme.typography.headlineSmall
    2 -> MaterialTheme.typography.titleMedium
    else -> MaterialTheme.typography.titleSmall
}

private fun LegalLine.annotated(): AnnotatedString = buildAnnotatedString { appendSpans(this@annotated) }

private fun labelled(label: LegalLine, value: LegalLine): AnnotatedString = buildAnnotatedString {
    if (label.isNotEmpty()) {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { label.forEach { append(it.text) } }
        append(": ")
    }
    appendSpans(value)
}

private fun AnnotatedString.Builder.appendSpans(line: LegalLine) {
    line.forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) } else append(span.text)
    }
}

private const val BULLET = "•"
private const val BULLET_INDENT = 16
