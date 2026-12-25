package com.businessdatamanager.feature.locations.form

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.BidiFormatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.Coordinates
import com.businessdatamanager.core.data.LocationLimits
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.component.rememberAnimationsOff
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.feature.locations.position.Measurement
import com.businessdatamanager.feature.locations.position.PositionReader
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** @property measurement the running measurement, if any */
internal class CoordinatesControl(
    val measurement: Measurement?,
    val onGet: () -> Unit,
    val onStop: () -> Unit,
    val onRemove: (id: String) -> Unit
)

/** The location's coordinates, and the button that takes the device's position. */
@Composable
internal fun CoordinatesSection(coordinates: List<Coordinates>, control: CoordinatesControl, enabled: Boolean) {
    val locale = formattingLocale()
    val text = remember(locale) { CoordinatesText(locale) }
    LabeledGroup(stringResource(R.string.locations_coordinates_label), error = null) {
        if (coordinates.isEmpty()) Text(stringResource(R.string.form_value_not_set))
        coordinates.forEach { Reading(it, text, enabled) { control.onRemove(it.id) } }
        when {
            control.measurement != null -> Measuring(control.measurement, text, control.onStop)

            coordinates.size < LocationLimits.COORDINATES ->
                OutlinedButton(onClick = control.onGet, enabled = enabled) {
                    Text(stringResource(R.string.locations_coordinates_get))
                }
        }
    }
}

@Composable
private fun Reading(value: Coordinates, text: CoordinatesText, enabled: Boolean, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(labeled(R.string.locations_latitude, text.degrees(value.latitude)))
            Text(labeled(R.string.locations_longitude, text.degrees(value.longitude)))
            Text(
                labeled(R.string.locations_accuracy, text.meters(value.accuracyMeters)) + "\n" + text.time(value),
                style = MaterialTheme.typography.bodySmall
            )
        }
        TextButton(onClick = onRemove, enabled = enabled) { Text(stringResource(R.string.capture_attachment_remove)) }
    }
}

/** The bar fills over the longest time a measurement takes. */
@Composable
private fun Measuring(measurement: Measurement, text: CoordinatesText, onStop: () -> Unit) {
    val elapsed = remember { Animatable(0f) }
    val stepwise = rememberAnimationsOff()
    LaunchedEffect(elapsed) {
        val duration = PositionReader.MAX_DURATION
        if (stepwise) {
            // Without system animations an animation would be over at once.
            repeat(duration.inWholeSeconds.toInt()) { second ->
                delay(1.seconds)
                elapsed.snapTo((second + 1f) / duration.inWholeSeconds)
            }
        } else {
            elapsed.animateTo(1f, tween(duration.inWholeMilliseconds.toInt(), easing = LinearEasing))
        }
    }
    LinearProgressIndicator(progress = { elapsed.value }, modifier = Modifier.fillMaxWidth())
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val accuracy = measurement.best?.let { text.meters(it.accuracyMeters) } ?: "…"
        Text(
            labeled(R.string.locations_accuracy, accuracy),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
        )
        OutlinedButton(onClick = onStop) { Text(stringResource(R.string.capture_audio_stop_recording)) }
    }
}

@Composable
private fun labeled(label: Int, value: String) =
    stringResource(R.string.records_list_field, stringResource(label), value)

/** Degrees, metres and times in the formatting locale. */
internal class CoordinatesText(private val locale: Locale) {
    private val bidi = BidiFormatter.getInstance(locale)
    private val degrees = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = Coordinates.FRACTION_DIGITS
        maximumFractionDigits = Coordinates.FRACTION_DIGITS
    }
    private val meters = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
    private val time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(ZoneId.systemDefault())

    fun degrees(value: BigDecimal): String = bidi.unicodeWrap(degrees.format(value) + "°")

    fun meters(value: Int): String = bidi.unicodeWrap(meters.format(Measure(value, MeasureUnit.METER)))

    fun time(value: Coordinates): String = time.format(value.takenAt)
}
