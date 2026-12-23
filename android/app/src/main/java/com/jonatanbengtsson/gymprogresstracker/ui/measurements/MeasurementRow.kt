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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

/** The date of the measurement above a summary of its values. */
@Composable
internal fun MeasurementRow(measurement: Measurement, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Text(text = formatDate(measurement.measuredAt), style = MaterialTheme.typography.titleMedium)
        Text(
            text = MeasurementType.entries.filter { it in measurement.values }
                .map { stringResource(R.string.measurement_summary, stringResource(it.label), it.format(measurement.values.getValue(it))) }
                .joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The date of the measurement above each of its values on a line of its own. */
@Composable
internal fun MeasurementDetails(measurement: Measurement) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(text = stringResource(R.string.measurements_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = formatDate(measurement.measuredAt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        for (type in MeasurementType.entries) {
            val value = measurement.values[type] ?: continue
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {}) {
                Text(
                    text = stringResource(type.label),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(text = type.format(value), style = MaterialTheme.typography.bodyLarge)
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
fun MeasurementDetailsPreview() {
    GymProgressTrackerTheme {
        MeasurementDetails(
            Measurement(
                id = Uuid.fromLongs(0, 1),
                measuredAt = Instant.parse("2026-10-09T06:30:00Z"),
                values = mapOf(MeasurementType.Weight to 82500, MeasurementType.Shoulders to 1200, MeasurementType.LeftArm to 385)
            )
        )
    }
}
