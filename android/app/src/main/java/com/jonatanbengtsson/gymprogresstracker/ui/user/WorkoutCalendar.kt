package com.jonatanbengtsson.gymprogresstracker.ui.user

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.ui.SecondaryText
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private const val DAYS_IN_WEEK = 7

/** The workouts by the day they were completed on in the device's time zone, in the same order. */
internal fun List<CompletedWorkout>.byCompletedDay(): Map<LocalDate, List<CompletedWorkout>> {
    val zone = ZoneId.systemDefault()
    return groupBy { it.completedAt.atZone(zone).toLocalDate() }
}

/** The measurements by the day they were taken on in the device's time zone, in the same order. */
internal fun List<Measurement>.byMeasuredDay(): Map<LocalDate, List<Measurement>> {
    val zone = ZoneId.systemDefault()
    return groupBy { it.measuredAt.atZone(zone).toLocalDate() }
}

/** The current date, read again on resume, as it may have changed while the app was in the background. */
@Composable
internal fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}

/** How a day is marked in the calendar. */
internal enum class DayStatus(@StringRes val label: Int?) {
    Workout(R.string.calendar_workout),
    NoWorkout(R.string.calendar_no_workout),

    /** Nothing to say about the day: it isn't over yet, or it's before the user's first workout. */
    Unmarked(null)
}

internal fun dayStatus(day: LocalDate, workoutDays: Set<LocalDate>, today: LocalDate): DayStatus {
    val firstWorkoutDay = workoutDays.minOrNull()
    return when {
        day in workoutDays -> DayStatus.Workout
        firstWorkoutDay != null && day > firstWorkoutDay && day < today -> DayStatus.NoWorkout
        else -> DayStatus.Unmarked
    }
}

/** What to say about a [day] without workouts when it's selected. */
@StringRes
internal fun emptyDayMessage(day: LocalDate, today: LocalDate): Int = when {
    day > today -> R.string.calendar_day_in_future
    day == today -> R.string.calendar_day_today_empty
    else -> R.string.calendar_day_empty
}

/** Shown in place of the workouts of a selected [day] that has none. */
@Composable
internal fun EmptyDayText(day: LocalDate, today: LocalDate, modifier: Modifier = Modifier) {
    SecondaryText(stringResource(emptyDayMessage(day, today)), modifier)
}

/** The weeks of [month], each starting on [firstDayOfWeek], with null for the days outside the month. */
internal fun weeksOf(month: YearMonth, firstDayOfWeek: DayOfWeek): List<List<LocalDate?>> {
    val daysBefore = Math.floorMod(month.atDay(1).dayOfWeek.value - firstDayOfWeek.value, DAYS_IN_WEEK)
    val days = List(daysBefore) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    return days.chunked(DAYS_IN_WEEK) { week -> week + List(DAYS_IN_WEEK - week.size) { null } }
}

/**
 * One month at a time, starting at the current one, with the days in [workoutDays] marked apart from the
 * days without a workout, and the days in [measurementDays] marked with a dot. Goes back as far as the month
 * of the first of them. [onSelectDay] is called with the tapped day, and with null when [selectedDay] is
 * tapped again or the month changes.
 */
@Composable
fun WorkoutCalendar(
    workoutDays: Set<LocalDate>,
    today: LocalDate,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    measurementDays: Set<LocalDate> = emptySet()
) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }

    val currentMonth = YearMonth.from(today)
    val firstMonth = (workoutDays + measurementDays).minOrNull()?.let { YearMonth.from(it) } ?: currentMonth
    var monthsBack by rememberSaveable { mutableLongStateOf(0L) }
    val month = currentMonth.minusMonths(monthsBack)

    fun showMonth(newMonthsBack: Long) {
        monthsBack = newMonthsBack
        onSelectDay(null)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = remember(month, locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(month) },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showMonth(monthsBack + 1) }, enabled = month > firstMonth) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.calendar_previous_month)
                )
            }
            IconButton(onClick = { showMonth(monthsBack - 1) }, enabled = month < currentMonth) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.calendar_next_month)
                )
            }
        }
        // Hidden from screen readers, as each day's description names its weekday.
        Row(modifier = Modifier.clearAndSetSemantics {}) {
            repeat(DAYS_IN_WEEK) { index ->
                Text(
                    text = firstDayOfWeek.plus(index.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        weeksOf(month, firstDayOfWeek).forEach { week ->
            Row {
                week.forEach { day ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (day != null) {
                            Day(
                                day = day,
                                status = dayStatus(day, workoutDays, today),
                                hasMeasurements = day in measurementDays,
                                isToday = day == today,
                                isSelected = day == selectedDay,
                                onClick = { onSelectDay(if (day == selectedDay) null else day) },
                                dateFormatter = dateFormatter
                            )
                        }
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            LegendItem(R.string.calendar_workout) { StatusCircle(DayStatus.Workout, size = 12.dp) }
            LegendItem(R.string.calendar_no_workout) { StatusCircle(DayStatus.NoWorkout, size = 12.dp) }
            if (measurementDays.isNotEmpty()) {
                LegendItem(R.string.calendar_measurements) { MeasurementDot(MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}

@Composable
private fun Day(
    day: LocalDate,
    status: DayStatus,
    hasMeasurements: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    dateFormatter: DateTimeFormatter
) {
    val description = listOfNotNull(
        dateFormatter.format(day),
        if (isToday) stringResource(R.string.calendar_today) else null,
        status.label?.let { stringResource(it) },
        if (hasMeasurements) stringResource(R.string.calendar_measurements) else null
    ).joinToString()
    val contentColor = when (status) {
        DayStatus.Workout -> MaterialTheme.colorScheme.onPrimary
        DayStatus.NoWorkout -> MaterialTheme.colorScheme.onSurfaceVariant
        DayStatus.Unmarked -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.onSurface
        isToday -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    StatusCircle(
        status = status,
        size = 36.dp,
        modifier = Modifier
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.Button, onClick = onClick)
            .border(2.dp, borderColor, CircleShape)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || status == DayStatus.Workout) FontWeight.Bold else null,
            color = contentColor
        )
        if (hasMeasurements) MeasurementDot(contentColor, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
    }
}

@Composable
private fun LegendItem(@StringRes label: Int, mark: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        mark()
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Marks a day with measurements. */
@Composable
private fun MeasurementDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(4.dp).background(color, CircleShape))
}

@Composable
private fun StatusCircle(
    status: DayStatus,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val color = when (status) {
        DayStatus.Workout -> MaterialTheme.colorScheme.primary
        DayStatus.NoWorkout -> MaterialTheme.colorScheme.surfaceContainerHighest
        DayStatus.Unmarked -> Color.Transparent
    }
    Box(
        modifier = modifier.size(size).background(color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Preview(showBackground = true)
@Composable
fun WorkoutCalendarPreview() {
    GymProgressTrackerTheme {
        WorkoutCalendar(
            workoutDays = setOf(2, 4, 7, 9, 14).map { LocalDate.of(2026, 10, it) }.toSet(),
            today = LocalDate.of(2026, 10, 16),
            selectedDay = LocalDate.of(2026, 10, 9),
            onSelectDay = {},
            measurementDays = setOf(3, 7, 14, 16).map { LocalDate.of(2026, 10, it) }.toSet()
        )
    }
}
