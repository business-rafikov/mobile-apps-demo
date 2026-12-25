package com.businessdatamanager.core.ui.component

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R

/** Whether the system animations are turned off; endless animations then stand still, some of them invisibly. */
@Composable
fun rememberAnimationsOff(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * The turning circle of every busy state, for places that name the work next to it. With the system animations turned
 * off it is a part of a ring that stands still (`claude/features/progress-feedback.md`, *Accessibility*).
 */
@Composable
fun BusyCircle(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color = ProgressIndicatorDefaults.circularColor
) {
    val stroke = if (size < SMALL_CIRCLE) 2.dp else ProgressIndicatorDefaults.CircularStrokeWidth
    val circle = modifier.size(size)
    if (rememberAnimationsOff()) {
        CircularProgressIndicator(
            progress = { STILL_PART },
            modifier = circle.endless(),
            color = color,
            strokeWidth = stroke
        )
    } else {
        CircularProgressIndicator(modifier = circle, color = color, strokeWidth = stroke)
    }
}

/** A [BusyCircle] without words around it: described for TalkBack, and with visible words while it stands still. */
@Composable
fun BusyIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color = ProgressIndicatorDefaults.circularColor
) {
    val description = stringResource(R.string.common_busy)
    if (!rememberAnimationsOff()) {
        BusyCircle(modifier.semantics { contentDescription = description }, size, color)
        return
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BusyCircle(size = size, color = color)
        Text(description, color = color, style = MaterialTheme.typography.labelLarge, overflow = TextOverflow.Ellipsis)
    }
}

/** The bar of work that cannot be measured yet; it stands still while the system animations are turned off. */
@Composable
internal fun BusyBar(modifier: Modifier = Modifier) = if (rememberAnimationsOff()) {
    LinearProgressIndicator(progress = { STILL_PART }, modifier = modifier.endless())
} else {
    LinearProgressIndicator(modifier = modifier)
}

/** Keeps TalkBack from reading the still part as a percentage. */
private fun Modifier.endless() = semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }

private const val STILL_PART = 0.7f
private val SMALL_CIRCLE = 32.dp
