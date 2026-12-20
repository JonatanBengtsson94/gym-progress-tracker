package com.jonatanbengtsson.gymprogresstracker.ui.history

import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FakeWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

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
        assertEquals(WorkoutDetailsUiState(workout = null), viewModel.uiState)

        workoutsRepository.completedWorkouts.value = listOf(legDay, pushDay)
        assertEquals(WorkoutDetailsUiState(workout = pushDay), viewModel.uiState)

        val renamed = pushDay.copy(name = "Chest Day")
        workoutsRepository.completedWorkouts.value = listOf(legDay, renamed)
        assertEquals(WorkoutDetailsUiState(workout = renamed), viewModel.uiState)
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
