package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.ExpandableSummary
import com.jonatanbengtsson.gymprogresstracker.ui.SecondaryText
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

/**
 * The date of the measurement above a summary of its values. [onClick] opens it for editing, and is null for a friend's,
 * which can't be edited.
 */
@Composable
internal fun MeasurementRow(measurement: Measurement, onClick: (() -> Unit)?) {
    val clickable = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)
    Column(modifier = Modifier.fillMaxWidth().then(clickable).padding(vertical = 8.dp)) {
        Text(text = formatDate(measurement.measuredAt), style = MaterialTheme.typography.titleMedium)
        MeasurementSummary(measurement.values)
    }
}

/** The number of [values], which expands to list them when tapped, or the value itself if there's only one. */
@Composable
private fun MeasurementSummary(values: Map<MeasurementType, Int>) {
    val single = values.entries.singleOrNull()
    if (single != null) {
        val (type, value) = single
        SecondaryText(stringResource(R.string.measurement_summary, stringResource(type.label), type.format(value)))
        return
    }
    ExpandableSummary(text = pluralStringResource(R.plurals.measurement_count, values.size, values.size)) {
        for (type in MeasurementType.entries) {
            val value = values[type] ?: continue
            Row(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                Text(
                    text = stringResource(type.label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(text = type.format(value), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun formatDate(instant: Instant): String {
    val dateFormatter = remember {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    }
    return dateFormatter.format(instant)
}

@Preview(showBackground = true)
@Composable
fun MeasurementRowPreview() {
    GymProgressTrackerTheme {
        MeasurementRow(
            Measurement(
                id = Uuid.fromLongs(0, 1),
                measuredAt = Instant.parse("2026-10-09T06:30:00Z"),
                values = mapOf(MeasurementType.Weight to 82500, MeasurementType.Shoulders to 1200, MeasurementType.LeftArm to 385)
            ),
            onClick = {}
        )
    }
}
