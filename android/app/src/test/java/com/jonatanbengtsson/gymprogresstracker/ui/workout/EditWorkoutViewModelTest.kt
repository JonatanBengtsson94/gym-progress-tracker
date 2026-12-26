package com.jonatanbengtsson.gymprogresstracker.ui.workout

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.FakeExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.FakeWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.SetEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExerciseEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

class EditWorkoutViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val bench = Exercise(testId(1), "Bench Press (Barbell)")
    private val dips = Exercise(testId(2), "Dips")
    private val squat = Exercise(testId(3), "Squat (Barbell)")
    private val pushDay = CompletedWorkout(
        id = testId(20),
        templateId = testId(10),
        name = "Push Day",
        startedAt = Instant.parse("2026-10-04T17:00:00Z"),
        completedAt = Instant.parse("2026-10-04T18:00:00Z"),
        exercises = listOf(
            WorkoutExercise(bench.id, bench.name, listOf(WorkoutSet(8, 60000), WorkoutSet(6, 62500))),
            WorkoutExercise(dips.id, dips.name, listOf(WorkoutSet(12, 0)))
        )
    )
    private val workoutsRepository = FakeWorkoutsRepository().apply { completedWorkouts.value = listOf(pushDay) }
    private val exercisesRepository = FakeExercisesRepository(listOf(bench, dips, squat))
    private val clock = Clock.fixed(Instant.parse("2026-10-05T12:00:00Z"), ZoneOffset.ofHours(2))

    // Created by the test, once the rule has set the main dispatcher.
    private val viewModel by lazy {
        EditWorkoutViewModel(pushDay.id, workoutsRepository, exercisesRepository, clock)
    }

    private val entries get() = viewModel.uiState.workoutExercises

    @Test
    fun `shows the workout's exercises with their sets as typed`() {
        assertEquals("Push Day", viewModel.uiState.name)
        assertFalse(viewModel.uiState.isLoading)
        assertFalse(viewModel.uiState.hasChanges)
        assertEquals(
            listOf(
                WorkoutExerciseEntry(bench, listOf(SetEntry("60", "8", id = 0), SetEntry("62.5", "6", id = 1))),
                WorkoutExerciseEntry(dips, listOf(SetEntry("", "12", id = 0)))
            ),
            entries
        )
    }

    @Test
    fun `is loading until the workout has been read`() {
        val workouts = FakeWorkoutsRepository()
        val viewModel = EditWorkoutViewModel(pushDay.id, workouts, FakeExercisesRepository())
        viewModel.save()
        assertTrue(viewModel.uiState.isLoading)
        assertFalse(viewModel.uiState.isSaved)

        workouts.completedWorkouts.value = listOf(pushDay)

        assertEquals("Push Day", viewModel.uiState.name)
    }

    @Test
    fun `changing a set leaves the others alone`() {
        viewModel.updateWeight(bench.id, 0, "57,5")
        viewModel.updateReps(bench.id, 0, "10")

        assertEquals(listOf(SetEntry("57,5", "10", id = 0), SetEntry("62.5", "6", id = 1)), entries[0].sets)
        assertTrue(viewModel.uiState.hasChanges)
    }

    @Test
    fun `input that isn't a weight or reps is ignored`() {
        viewModel.updateWeight(bench.id, 0, "60.555")
        viewModel.updateReps(bench.id, 0, "8.5")

        assertFalse(viewModel.uiState.hasChanges)
    }

    @Test
    fun `the edited workout is saved`() {
        viewModel.updateWeight(bench.id, 0, "57,5")
        viewModel.removeSet(bench.id, 1)
        viewModel.addSet(bench.id)
        viewModel.removeExercise(dips.id)
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")

        viewModel.save()

        val expected = listOf(
            WorkoutExercise(bench.id, bench.name, listOf(WorkoutSet(8, 57500), WorkoutSet(8, 57500))),
            WorkoutExercise(squat.id, squat.name, listOf(WorkoutSet(5, 0)))
        )
        assertEquals(listOf(FakeWorkoutsRepository.Edit(pushDay.id, pushDay.startedAt, pushDay.completedAt, expected)), workoutsRepository.edits)
        assertTrue(viewModel.uiState.isSaved)
    }

    @Test
    fun `a created exercise is added`() {
        viewModel.createExercise("Cable Kickback")

        assertEquals(listOf(bench.name, dips.name, "Cable Kickback"), entries.map { it.exercise.name })
    }

    @Test
    fun `renaming an exercise also renames it in the workout, which isn't a change to save`() {
        exercisesRepository.ownExerciseIds.value = setOf(dips.id)

        viewModel.renameExercise(dips.id, "Ring Dips")

        assertEquals(setOf(dips.id), viewModel.uiState.ownExerciseIds)
        assertEquals(listOf(bench.name, "Ring Dips"), entries.map { it.exercise.name })
        assertFalse(viewModel.uiState.hasChanges)
    }

    @Test
    fun `the workout keeps a deleted exercise`() {
        viewModel.deleteExercise(dips.id)
        viewModel.deleteExercise(squat.id)

        assertEquals(listOf(bench), viewModel.uiState.exercises)
        assertEquals(listOf(bench, dips), entries.map { it.exercise })
        assertEquals(listOf(dips.id), exercisesRepository.deletedInUnsavedWorkout)
    }

    @Test
    fun `an exercise already in the workout isn't added again`() {
        viewModel.addExercise(dips)

        assertFalse(viewModel.uiState.hasChanges)
    }

    @Test
    fun `saving without changes closes without an edit`() {
        viewModel.save()

        assertTrue(viewModel.uiState.isSaved)
        assertEquals(emptyList<FakeWorkoutsRepository.Edit>(), workoutsRepository.edits)
    }

    @Test
    fun `a set without reps can't be saved`() {
        viewModel.updateReps(dips.id, 0, "0")

        viewModel.save()

        assertEquals(R.string.edit_workout_error_reps, viewModel.uiState.saveErrorMessage)
        assertFalse(viewModel.uiState.isSaved)
        assertEquals(emptyList<FakeWorkoutsRepository.Edit>(), workoutsRepository.edits)
    }

    @Test
    fun `an exercise without sets is left out, and a workout without any can't be saved`() {
        viewModel.removeSet(dips.id, 0)
        viewModel.removeExercise(bench.id)

        viewModel.save()
        assertEquals(R.string.edit_workout_error_no_sets, viewModel.uiState.saveErrorMessage)

        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")
        viewModel.save()

        assertEquals(listOf(listOf(squat.id)), workoutsRepository.edits.map { edit -> edit.exercises.map { it.exerciseId } })
    }

    // The workout is 19:00 to 20:00 in the clock's time zone.

    @Test
    fun `an earlier end is saved`() {
        viewModel.updateEndTime(LocalTime.of(19, 45))
        viewModel.save()

        assertEquals(
            listOf(FakeWorkoutsRepository.Edit(pushDay.id, pushDay.startedAt, Instant.parse("2026-10-04T17:45:00Z"), pushDay.exercises)),
            workoutsRepository.edits
        )
    }

    @Test
    fun `a workout left running until the next day can end on the day it started`() {
        workoutsRepository.completedWorkouts.value = listOf(pushDay.copy(completedAt = Instant.parse("2026-10-05T06:00:00Z")))

        viewModel.updateEndTime(LocalTime.of(20, 30))

        assertEquals(Instant.parse("2026-10-04T18:30:00Z"), viewModel.uiState.completedAt)
    }

    @Test
    fun `an end earlier in the day than the start is the next day`() {
        viewModel.updateEndTime(LocalTime.of(0, 30))

        assertEquals(Instant.parse("2026-10-04T22:30:00Z"), viewModel.uiState.completedAt)
    }

    @Test
    fun `the start changes on the same day`() {
        viewModel.updateStartTime(LocalTime.of(18, 30))

        assertEquals(Instant.parse("2026-10-04T16:30:00Z"), viewModel.uiState.startedAt)
        assertEquals(pushDay.completedAt, viewModel.uiState.completedAt)
        assertTrue(viewModel.uiState.hasChanges)
    }

    @Test
    fun `picking the same time changes nothing, not even the seconds`() {
        workoutsRepository.completedWorkouts.value = listOf(pushDay.copy(completedAt = pushDay.completedAt.plusSeconds(42)))

        viewModel.updateEndTime(LocalTime.of(20, 0))

        assertFalse(viewModel.uiState.hasChanges)
    }

    @Test
    fun `a workout can't start after it ends`() {
        viewModel.updateStartTime(LocalTime.of(21, 0))

        viewModel.save()

        assertEquals(R.string.edit_workout_error_end_before_start, viewModel.uiState.saveErrorMessage)
        assertEquals(emptyList<FakeWorkoutsRepository.Edit>(), workoutsRepository.edits)
    }

    @Test
    fun `a workout can't end in the future`() {
        // The clock is at 14:00 the day after the workout.
        viewModel.updateEndTime(LocalTime.of(18, 0))

        viewModel.save()

        assertEquals(R.string.edit_workout_error_future, viewModel.uiState.saveErrorMessage)
        assertEquals(emptyList<FakeWorkoutsRepository.Edit>(), workoutsRepository.edits)
    }
}
