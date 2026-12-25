package com.businessdatamanager.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.theme.LocalBrandLogo

/**
 * The main page (`claude/main/ui.md`, *Main page*): the New item shortcut, the main sections as large buttons and the
 * additional sections as smaller buttons below them, all without opening a menu.
 *
 * @param notice a closable message above the buttons, such as the backup reminder; usually nothing
 */
@Composable
internal fun HomeScreen(
    title: String,
    newItemName: String,
    sections: List<SectionEntry>,
    onNewItem: () -> Unit,
    modifier: Modifier = Modifier,
    notice: @Composable () -> Unit = {}
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LocalBrandLogo.current?.let { logo ->
                    // Decorative: the app name beside it says the same.
                    Image(painterResource(logo), contentDescription = null, modifier = Modifier.size(40.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
            }
            notice()
            FilledTonalButton(onClick = onNewItem, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                IllustratedIcon(Illustration.ADD, contentDescription = null, size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Text(newItemName, style = MaterialTheme.typography.titleMedium)
            }
            ButtonRows(
                sections.filter { it.isMain },
                maxPerRow = MAIN_PER_ROW,
                minWidth = MAIN_MIN_WIDTH
            ) { entry, rowModifier ->
                MainSectionButton(entry, onClick = entry.onOpen, modifier = rowModifier)
            }
            ButtonRows(
                sections.filterNot { it.isMain },
                maxPerRow = ADDITIONAL_PER_ROW,
                minWidth = ADDITIONAL_MIN_WIDTH
            ) { entry, rowModifier ->
                AdditionalSectionButton(entry, onClick = entry.onOpen, modifier = rowModifier)
            }
        }
    }
}

/**
 * Lays [entries] out in rows of equally wide buttons, at most [maxPerRow] and as many as fit at [minWidth] each, scaled
 * with the font size, so that names are not broken inside words; a short last row keeps the same widths.
 */
@Composable
private fun ButtonRows(
    entries: List<SectionEntry>,
    maxPerRow: Int,
    minWidth: Dp,
    button: @Composable (SectionEntry, Modifier) -> Unit
) = BoxWithConstraints {
    val fontScale = LocalDensity.current.fontScale
    val perRow = (maxWidth / (minWidth * fontScale)).toInt().coerceIn(1, maxPerRow)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        entries.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { entry -> button(entry, Modifier.weight(1f)) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MainSectionButton(entry: SectionEntry, onClick: () -> Unit, modifier: Modifier) {
    ElevatedCard(onClick = onClick, modifier = modifier.heightIn(min = 112.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IllustratedIcon(entry.icon, contentDescription = null, size = 48.dp)
            Text(entry.name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun AdditionalSectionButton(entry: SectionEntry, onClick: () -> Unit, modifier: Modifier) {
    OutlinedCard(onClick = onClick, modifier = modifier.heightIn(min = 56.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IllustratedIcon(entry.icon, contentDescription = null, size = 32.dp)
            Text(entry.name, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private const val MAIN_PER_ROW = 3
private const val ADDITIONAL_PER_ROW = 2
private val MAIN_MIN_WIDTH = 100.dp
private val ADDITIONAL_MIN_WIDTH = 150.dp
