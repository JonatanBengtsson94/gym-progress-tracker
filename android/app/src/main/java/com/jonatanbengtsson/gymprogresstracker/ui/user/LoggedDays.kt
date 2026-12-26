package com.jonatanbengtsson.gymprogresstracker.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.history.WorkoutRow
import com.jonatanbengtsson.gymprogresstracker.ui.measurements.MeasurementRow
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import java.time.LocalDate
import kotlin.uuid.Uuid

/**
 * A calendar above the workouts and measurements of the day selected in it. The measurements can't be
 * opened if [onMeasurementClick] is null.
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

@Preview(showBackground = true)
@Composable
fun LoggedDaysPreview() {
    val measurement = Measurement(
        id = Uuid.fromLongs(0, 1),
        measuredAt = Instant.parse("2026-10-09T06:30:00Z"),
        values = mapOf(MeasurementType.Weight to 82_500)
    )
    GymProgressTrackerTheme {
        LoggedDays(
            workoutsByDay = setOf(5, 7, 12).associate { LocalDate.of(2026, 10, it) to emptyList() },
            measurementsByDay = mapOf(LocalDate.of(2026, 10, 9) to listOf(measurement)),
            today = LocalDate.of(2026, 10, 16),
            onWorkoutClick = {},
            onMeasurementClick = null
        )
    }
}
