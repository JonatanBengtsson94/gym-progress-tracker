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
        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository.completedWorkouts, exercisesRepository)
        assertEquals(ExerciseHistoryUiState(performances = emptyList()), viewModel.uiState)

        workoutsRepository.completedWorkouts.value = listOf(newest, withoutBenchPress, oldest)

        assertEquals(
            ExerciseHistoryUiState(
                exerciseName = "Bench Press (Barbell)",
                performances = listOf(
                    ExercisePerformance(newest.id, "Push Day", newest.completedAt, newSets, recordIndexes = setOf(0, 1)),
                    ExercisePerformance(oldest.id, "Chest Day", oldest.completedAt, oldSets)
                )
            ),
            viewModel.uiState
        )
    }

    @Test
    fun `the record for a number of reps is the heaviest set with at least that many, from any workout`() {
        fun benchPressSets(vararg sets: WorkoutSet) = WorkoutExercise(benchPress, "Bench Press", sets.toList())
        workoutsRepository.completedWorkouts.value = listOf(
            workout(21, "Push Day", "2026-10-06T18:00:00Z", dips, benchPressSets(WorkoutSet(5, 100_000), WorkoutSet(4, 90_000))),
            workout(20, "Push Day", "2026-10-04T18:00:00Z", benchPressSets(WorkoutSet(3, 120_000), WorkoutSet(6, 80_000)))
        )

        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository.completedWorkouts, exercisesRepository)

        assertEquals(
            listOf(1 to 120_000, 2 to 120_000, 3 to 120_000, 4 to 100_000, 5 to 100_000, 6 to 80_000),
            viewModel.uiState.records.map { it.reps to it.set.weightGrams }
        )
    }

    @Test
    fun `a record is dated when its weight was first lifted for that many reps`() {
        fun benchPressSets(vararg sets: WorkoutSet) = WorkoutExercise(benchPress, "Bench Press", sets.toList())
        val repeated = workout(22, "Push Day", "2026-10-06T18:00:00Z", benchPressSets(WorkoutSet(3, 100_000)))
        val first = workout(21, "Push Day", "2026-10-04T18:00:00Z", benchPressSets(WorkoutSet(2, 100_000)))
        val lighter = workout(20, "Push Day", "2026-10-02T18:00:00Z", benchPressSets(WorkoutSet(3, 90_000)))
        workoutsRepository.completedWorkouts.value = listOf(repeated, first, lighter)

        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository.completedWorkouts, exercisesRepository)

        assertEquals(
            listOf(first.completedAt, first.completedAt, repeated.completedAt),
            viewModel.uiState.records.map { it.achievedAt }
        )
    }

    @Test
    fun `an exercise that has never been completed has its name but no sets`() {
        exercisesRepository.exercises.value = listOf(Exercise(dips.exerciseId, "Dips"), Exercise(benchPress, "Bench Press"))
        workoutsRepository.completedWorkouts.value = listOf(withoutBenchPress)

        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository.completedWorkouts, exercisesRepository)

        assertEquals(ExerciseHistoryUiState(exerciseName = "Bench Press", performances = emptyList()), viewModel.uiState)
    }

    @Test
    fun `keeps the name when the last workout with the exercise is removed`() {
        workoutsRepository.completedWorkouts.value = listOf(oldest)
        val viewModel = ExerciseHistoryViewModel(benchPress, workoutsRepository.completedWorkouts, exercisesRepository)

        workoutsRepository.completedWorkouts.value = emptyList()

        assertEquals(ExerciseHistoryUiState(exerciseName = "Bench Press", performances = emptyList()), viewModel.uiState)
    }
}
