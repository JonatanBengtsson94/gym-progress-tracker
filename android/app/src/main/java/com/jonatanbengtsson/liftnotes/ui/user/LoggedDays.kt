package com.jonatanbengtsson.liftnotes.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.CompletedWorkout
import com.jonatanbengtsson.liftnotes.data.Measurement
import com.jonatanbengtsson.liftnotes.data.MeasurementType
import com.jonatanbengtsson.liftnotes.ui.SecondaryText
import com.jonatanbengtsson.liftnotes.ui.history.WorkoutRow
import com.jonatanbengtsson.liftnotes.ui.measurements.MeasurementRow
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme
import java.time.Instant
import java.time.LocalDate
import kotlin.uuid.Uuid

/**
 * How many workouts and measurements there are in total, above a calendar and what was logged on the day
 * selected in it. The measurements can't be opened if [onMeasurementClick] is null.
 */
@Composable
internal fun LoggedDays(
    workoutsByDay: Map<LocalDate, List<CompletedWorkout>>,
    measurementsByDay: Map<LocalDate, List<Measurement>>,
    today: LocalDate,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    onMeasurementClick: ((measurementId: Uuid) -> Unit)?,
    modifier: Modifier = Modifier
) {
    var selectedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val shownWorkouts = workoutsByDay[selectedDay].orEmpty()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Totals(
            workouts = workoutsByDay.values.sumOf { it.size },
            measurements = measurementsByDay.values.flatten().sumOf { it.values.size }
        )
        WorkoutCalendar(
            workoutDays = workoutsByDay.keys,
            today = today,
            selectedDay = selectedDay,
            onSelectDay = { selectedDay = it },
            measurementDays = measurementsByDay.keys
        )
        selectedDay?.let { day ->
            if (shownWorkouts.isEmpty()) {
                HorizontalDivider()
                EmptyDayText(day, today)
            }
        }
        shownWorkouts.forEach { workout ->
            key(workout.id) {
                HorizontalDivider()
                WorkoutRow(workout, onClick = { onWorkoutClick(workout.id) })
            }
        }
        measurementsByDay[selectedDay].orEmpty().forEach { measurement ->
            key(measurement.id) {
                HorizontalDivider()
                MeasurementRow(measurement, onClick = onMeasurementClick?.let { { it(measurement.id) } })
            }
        }
    }
}

/** How many workouts there are, and how many things have been measured, which can be several at a time. */
@Composable
private fun Totals(workouts: Int, measurements: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Total(workouts, pluralStringResource(R.plurals.total_workouts, workouts), Modifier.weight(1f))
        Total(measurements, pluralStringResource(R.plurals.total_measurements, measurements), Modifier.weight(1f))
    }
}

/** The [count] above what it's the number of, read out together by screen readers. */
@Composable
private fun Total(count: Int, label: String, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(text = "$count", style = MaterialTheme.typography.headlineSmall)
        SecondaryText(label)
    }
}

@Preview(showBackground = true)
@Composable
fun LoggedDaysPreview() {
    val measurement = Measurement(
        id = Uuid.fromLongs(0, 1),
        measuredAt = Instant.parse("2026-10-09T06:30:00Z"),
        values = mapOf(MeasurementType.Weight to 82_500)
    )
    LiftnotesTheme {
        LoggedDays(
            workoutsByDay = setOf(5, 7, 12).associate { LocalDate.of(2026, 10, it) to emptyList() },
            measurementsByDay = mapOf(LocalDate.of(2026, 10, 9) to listOf(measurement)),
            today = LocalDate.of(2026, 10, 16),
            onWorkoutClick = {},
            onMeasurementClick = null
        )
    }
}
