package com.jonatanbengtsson.gymprogresstracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ActiveWorkoutTest {

    private val squat = Exercise(testId(1), "Squat (Barbell)")
    private val benchPress = Exercise(testId(2), "Bench Press (Barbell)")
    private val created = Exercise(testId(3), "squat (barbell)")

    @Test
    fun `replacing an exercise keeps its sets and place`() {
        val sets = listOf(SetEntry("100", "5", completed = true), SetEntry("100", "3", id = 1))
        val workout = ActiveWorkout(exercises = listOf(WorkoutExerciseEntry(created, sets), WorkoutExerciseEntry(benchPress)))

        assertEquals(
            listOf(WorkoutExerciseEntry(squat, sets), WorkoutExerciseEntry(benchPress)),
            workout.replaceExercise(created.id, squat).exercises
        )
    }

    @Test
    fun `replacing an exercise with one already in the workout puts their sets together under ids of their own`() {
        val workout = ActiveWorkout(
            exercises = listOf(
                WorkoutExerciseEntry(squat, listOf(SetEntry("100", "5"))),
                WorkoutExerciseEntry(benchPress),
                WorkoutExerciseEntry(created, listOf(SetEntry("60", "8")))
            )
        )

        assertEquals(
            listOf(
                WorkoutExerciseEntry(squat, listOf(SetEntry("100", "5", id = 0), SetEntry("60", "8", id = 1))),
                WorkoutExerciseEntry(benchPress)
            ),
            workout.replaceExercise(created.id, squat).exercises
        )
    }

    @Test
    fun `replacing an exercise the workout doesn't have changes nothing`() {
        val workout = ActiveWorkout(exercises = listOf(WorkoutExerciseEntry(benchPress)))

        assertEquals(workout, workout.replaceExercise(created.id, squat))
    }
}
