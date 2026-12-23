package com.jonatanbengtsson.gymprogresstracker.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RecordsTest {

    private val squat = testId(1)
    private val benchPress = testId(2)

    private fun workout(vararg exercises: WorkoutExercise) =
        CompletedWorkout(testId(20), testId(10), "Leg day", Instant.EPOCH, Instant.EPOCH, exercises.toList())

    private fun squats(vararg sets: WorkoutSet) = WorkoutExercise(squat, "Squat", sets.toList())

    @Test
    fun `a set heavier than every earlier one of as many reps beats a record`() {
        val earlier = listOf(workout(squats(WorkoutSet(3, 100_000))), workout(squats(WorkoutSet(3, 95_000))))

        assertEquals(setOf(0), listOf(WorkoutSet(3, 102_500)).recordIndexes(squat, earlier))
        assertEquals(emptySet<Int>(), listOf(WorkoutSet(3, 100_000)).recordIndexes(squat, earlier))
        assertEquals(emptySet<Int>(), listOf(WorkoutSet(3, 97_500)).recordIndexes(squat, earlier))
    }

    @Test
    fun `the first set of a number of reps beats no record`() {
        val otherExercise = WorkoutExercise(benchPress, "Bench Press", listOf(WorkoutSet(3, 60_000)))
        val earlier = listOf(workout(otherExercise, squats(WorkoutSet(2, 100_000))))

        assertEquals(emptySet<Int>(), listOf(WorkoutSet(3, 110_000), WorkoutSet(3, 115_000)).recordIndexes(squat, earlier))
    }

    @Test
    fun `an earlier set counts towards fewer reps than its own`() {
        val earlier = listOf(workout(squats(WorkoutSet(5, 100_000), WorkoutSet(3, 90_000))))

        assertEquals(setOf(1), listOf(WorkoutSet(3, 95_000), WorkoutSet(3, 105_000)).recordIndexes(squat, earlier))
    }

    @Test
    fun `a set also has to beat those before it in the workout`() {
        val earlier = listOf(workout(squats(WorkoutSet(5, 100_000))))
        val sets = listOf(WorkoutSet(3, 105_000), WorkoutSet(3, 105_000), WorkoutSet(3, 110_000), WorkoutSet(2, 107_500))

        assertEquals(setOf(0, 2), sets.recordIndexes(squat, earlier))
    }

    @Test
    fun `a beaten record comes with the old one and when it was first achieved`() {
        val first = Instant.parse("2026-10-02T18:00:00Z")
        val old = WorkoutSet(5, 100_000)
        val earlier = listOf(
            workout(squats(WorkoutSet(3, 90_000))).copy(completedAt = Instant.parse("2026-10-06T18:00:00Z")),
            workout(squats(old)).copy(completedAt = Instant.parse("2026-10-04T18:00:00Z")),
            workout(squats(old)).copy(completedAt = first)
        )

        assertEquals(
            listOf(BeatenRecord("Squat", WorkoutSet(3, 105_000), AchievedSet(old, first))),
            listOf(squats(WorkoutSet(3, 95_000), WorkoutSet(3, 105_000))).beatenRecords(earlier)
        )
    }

    @Test
    fun `only the best of the sets that beat the same record is included`() {
        val earlier = listOf(workout(squats(WorkoutSet(5, 100_000))))
        val sets = squats(WorkoutSet(2, 105_000), WorkoutSet(3, 105_000), WorkoutSet(3, 110_000), WorkoutSet(1, 120_000))

        assertEquals(
            listOf(WorkoutSet(3, 110_000), WorkoutSet(1, 120_000)),
            listOf(sets).beatenRecords(earlier).map { it.set }
        )
    }
}
