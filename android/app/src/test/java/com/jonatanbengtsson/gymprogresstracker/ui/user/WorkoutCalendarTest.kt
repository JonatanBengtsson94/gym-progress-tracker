package com.jonatanbengtsson.gymprogresstracker.ui.user

import com.jonatanbengtsson.gymprogresstracker.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class WorkoutCalendarTest {

    private val today = LocalDate.of(2026, 10, 16)
    private val workoutDays = setOf(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 9))

    private fun statusOf(dayOfMonth: Int, workoutDays: Set<LocalDate> = this.workoutDays) =
        dayStatus(LocalDate.of(2026, 10, dayOfMonth), workoutDays, today)

    @Test
    fun `a day with a workout is marked as one`() {
        assertEquals(DayStatus.Workout, statusOf(5))
        assertEquals(DayStatus.Workout, statusOf(16, workoutDays + today))
    }

    @Test
    fun `past days since the first workout are marked as without one`() {
        assertEquals(DayStatus.NoWorkout, statusOf(6))
        assertEquals(DayStatus.NoWorkout, statusOf(15))
    }

    @Test
    fun `days before the first workout are unmarked`() {
        assertEquals(DayStatus.Unmarked, statusOf(4))
        assertEquals(DayStatus.Unmarked, statusOf(4, workoutDays = emptySet()))
    }

    @Test
    fun `today without a workout and the days after it are unmarked`() {
        assertEquals(DayStatus.Unmarked, statusOf(16))
        assertEquals(DayStatus.Unmarked, statusOf(17))
    }

    @Test
    fun `an empty day's message depends on whether it's past, today or in the future`() {
        assertEquals(R.string.calendar_day_empty, emptyDayMessage(today.minusDays(1), today))
        assertEquals(R.string.calendar_day_today_empty, emptyDayMessage(today, today))
        assertEquals(R.string.calendar_day_in_future, emptyDayMessage(today.plusDays(1), today))
    }

    @Test
    fun `weeks start on the given day and leave out the days of other months`() {
        // October 2026 starts on a Thursday.
        val october = YearMonth.of(2026, 10)

        val fromMonday = weeksOf(october, DayOfWeek.MONDAY)
        val fromSunday = weeksOf(october, DayOfWeek.SUNDAY)

        assertEquals(listOf(null, null, null, 1, 2, 3, 4), fromMonday.first().map { it?.dayOfMonth })
        assertEquals(listOf(26, 27, 28, 29, 30, 31, null), fromMonday.last().map { it?.dayOfMonth })
        assertEquals(listOf(null, null, null, null, 1, 2, 3), fromSunday.first().map { it?.dayOfMonth })
        assertEquals((1..31).toList(), fromMonday.flatten().mapNotNull { it?.dayOfMonth })
    }
}
