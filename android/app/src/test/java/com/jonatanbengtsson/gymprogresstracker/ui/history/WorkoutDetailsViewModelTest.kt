package com.jonatanbengtsson.gymprogresstracker.ui.history

import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FakeWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class WorkoutDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val workoutsRepository = FakeWorkoutsRepository()

    private val pushDay = CompletedWorkout(
        id = testId(20),
        templateId = testId(10),
        name = "Push Day",
        startedAt = Instant.parse("2026-10-04T17:00:00Z"),
        completedAt = Instant.parse("2026-10-04T18:00:00Z"),
        exercises = emptyList()
    )
    private val legDay = pushDay.copy(id = testId(21), templateId = testId(11), name = "Leg Day")

    @Test
    fun `shows the workout with the id as it changes`() {
        val viewModel = WorkoutDetailsViewModel(pushDay.id, workoutsRepository.completedWorkouts, workoutsRepository)
        assertEquals(WorkoutDetailsUiState(isMissing = true), viewModel.uiState)

        workoutsRepository.completedWorkouts.value = listOf(legDay, pushDay)
        assertEquals(WorkoutDetailsUiState(workout = pushDay), viewModel.uiState)

        val renamed = pushDay.copy(name = "Chest Day")
        workoutsRepository.completedWorkouts.value = listOf(legDay, renamed)
        assertEquals(WorkoutDetailsUiState(workout = renamed), viewModel.uiState)
    }

    @Test
    fun `marks the sets that beat a record from before the workout`() {
        fun squats(weightGrams: Int) = listOf(WorkoutExercise(testId(1), "Squat", listOf(WorkoutSet(3, weightGrams))))
        val newer = legDay.copy(id = testId(22), exercises = squats(120_000))
        val shown = legDay.copy(exercises = squats(110_000))
        val older = legDay.copy(id = testId(20), exercises = squats(100_000))
        workoutsRepository.completedWorkouts.value = listOf(newer, shown, older)
        val viewModel = WorkoutDetailsViewModel(shown.id, workoutsRepository.completedWorkouts, workoutsRepository)
        assertEquals(mapOf(testId(1) to setOf(0)), viewModel.uiState.recordIndexes)

        workoutsRepository.completedWorkouts.value = listOf(newer, shown)
        assertEquals(emptyMap<Uuid, Set<Int>>(), viewModel.uiState.recordIndexes)
    }

    @Test
    fun `keeps showing a workout that is removed`() {
        workoutsRepository.completedWorkouts.value = listOf(legDay, pushDay)
        val viewModel = WorkoutDetailsViewModel(pushDay.id, workoutsRepository.completedWorkouts, workoutsRepository)

        workoutsRepository.completedWorkouts.value = listOf(legDay)

        assertEquals(WorkoutDetailsUiState(workout = pushDay), viewModel.uiState)
    }

    @Test
    fun `deleting deletes only that workout`() {
        workoutsRepository.completedWorkouts.value = listOf(legDay, pushDay)
        val viewModel = WorkoutDetailsViewModel(pushDay.id, workoutsRepository.completedWorkouts, workoutsRepository)

        viewModel.delete()

        assertEquals(listOf(legDay), workoutsRepository.completedWorkouts.value)
        assertEquals(WorkoutDetailsUiState(workout = pushDay, isDeleted = true), viewModel.uiState)
    }
}
