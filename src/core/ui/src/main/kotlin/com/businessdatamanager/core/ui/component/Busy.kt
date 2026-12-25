package com.businessdatamanager.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import kotlinx.coroutines.delay

/**
 * Whether the busy indicator for [busy] is visible: not before [BusyTiming.SHOW_DELAY_MS], and once shown for at least
 * [BusyTiming.MIN_VISIBLE_MS]. Fast actions never show it, so the screen does not flicker.
 */
@Composable
fun rememberBusyIndicatorVisible(busy: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy && !shown) {
            delay(BusyTiming.SHOW_DELAY_MS)
            shown = true
        }
    }
    LaunchedEffect(shown) {
        if (shown) {
            holding = true
            delay(BusyTiming.MIN_VISIBLE_MS)
            holding = false
        }
    }
    LaunchedEffect(busy, holding) {
        if (!busy && !holding) shown = false
    }
    return shown && (busy || holding)
}

/**
 * A button whose action may take a moderate time (`claude/features/progress-feedback.md`). While [busy] it is disabled
 * at once (double-activation guard); after the delay the indicator replaces the label inside the button, which keeps
 * its size. The ViewModel owns [busy] and ignores a second start of the same action.
 */
@Composable
fun BusyButton(
    text: String,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val indicatorVisible = rememberBusyIndicatorVisible(busy)
    Button(onClick = onClick, enabled = enabled && !busy, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            // The label stays in the layout (invisible) so the button never changes its size.
            Text(text = text, modifier = Modifier.alpha(if (indicatorVisible) 0f else 1f))
            if (indicatorVisible) {
                BusyIndicator(size = BUTTON_INDICATOR_SIZE, color = LocalContentColor.current)
            }
        }
    }
}

/**
 * The loading state of a screen or content area (`claude/main/architecture.md`, *Coding conventions*): the indicator
 * centred after the delay, and after [BusyTiming.STILL_WORKING_MS] a line saying that it is still working.
 */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val visible = rememberBusyIndicatorVisible(busy = true)
    var stillWorking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(BusyTiming.STILL_WORKING_MS)
        stillWorking = true
    }
    Box(modifier = modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        if (visible) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BusyIndicator()
                if (stillWorking) {
                    Text(
                        text = stringResource(R.string.common_busy_still_working),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
}

/** The small indicator shown as the last item while the next page of a list loads. */
@Composable
fun NextPageLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier.padding(16.dp), contentAlignment = Alignment.Center) {
        BusyIndicator(size = LIST_INDICATOR_SIZE)
    }
}

private val BUTTON_INDICATOR_SIZE = 20.dp
private val LIST_INDICATOR_SIZE = 24.dp
