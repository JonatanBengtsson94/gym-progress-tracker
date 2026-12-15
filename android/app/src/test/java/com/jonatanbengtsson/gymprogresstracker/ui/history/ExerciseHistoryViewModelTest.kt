package com.jonatanbengtsson.gymprogresstracker.ui.history

import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.FakeExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.FakeWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class ExerciseHistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val workoutsRepository = FakeWorkoutsRepository()
    private val exercisesRepository = FakeExercisesRepository()

    private val benchPress = testId(1)
    private val dips = WorkoutExercise(testId(2), "Dips", listOf(WorkoutSet(reps = 12, weightGrams = 0)))
    private val newSets = listOf(WorkoutSet(reps = 8, weightGrams = 62_500), WorkoutSet(reps = 6, weightGrams = 65_000))
    private val oldSets = listOf(WorkoutSet(reps = 8, weightGrams = 60_000))

    private fun workout(n: Int, name: String, completedAt: String, vararg exercises: WorkoutExercise) = CompletedWorkout(
        id = testId(n),
        templateId = testId(10),
        name = name,
        startedAt = Instant.parse(completedAt).minusSeconds(3600),
        completedAt = Instant.parse(completedAt),
        exercises = exercises.toList()
    )

    private val newest = workout(22, "Push Day", "2026-10-06T18:00:00Z", dips, WorkoutExercise(benchPress, "Bench Press (Barbell)", newSets))
    private val withoutBenchPress = workout(21, "Dips Day", "2026-10-05T18:00:00Z", dips)
    private val oldest = workout(20, "Chest Day", "2026-10-04T18:00:00Z", WorkoutExercise(benchPress, "Bench Press", oldSets))

    @Test
    fun `shows the exercise's sets in each workout that has it, under its newest name`() {
        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository, exercisesRepository)
        assertEquals(ExerciseHistoryUiState(performances = emptyList()), viewModel.uiState)

        workoutsRepository.completedWorkouts.value = listOf(newest, withoutBenchPress, oldest)

        assertEquals(
            ExerciseHistoryUiState(
                exerciseName = "Bench Press (Barbell)",
                performances = listOf(
                    ExercisePerformance(newest.id, "Push Day", newest.completedAt, newSets),
                    ExercisePerformance(oldest.id, "Chest Day", oldest.completedAt, oldSets)
                )
            ),
            viewModel.uiState
        )
    }

    @Test
    fun `an exercise that has never been completed has its name but no sets`() {
        exercisesRepository.exercises.value = listOf(Exercise(dips.exerciseId, "Dips"), Exercise(benchPress, "Bench Press"))
        workoutsRepository.completedWorkouts.value = listOf(withoutBenchPress)

        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository, exercisesRepository)

        assertEquals(ExerciseHistoryUiState(exerciseName = "Bench Press", performances = emptyList()), viewModel.uiState)
    }

    @Test
    fun `keeps the name when the last workout with the exercise is removed`() {
        workoutsRepository.completedWorkouts.value = listOf(oldest)
        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository, exercisesRepository)

        workoutsRepository.completedWorkouts.value = emptyList()

        assertEquals(ExerciseHistoryUiState(exerciseName = "Bench Press", performances = emptyList()), viewModel.uiState)
    }
}
