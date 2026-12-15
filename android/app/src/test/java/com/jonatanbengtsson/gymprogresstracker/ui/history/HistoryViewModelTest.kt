package com.jonatanbengtsson.gymprogresstracker.ui.history

import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FakeWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class HistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `shows the completed workouts as they change`() {
        val workoutsRepository = FakeWorkoutsRepository()
        val viewModel = HistoryViewModel(workoutsRepository)
        assertEquals(HistoryUiState(workouts = emptyList()), viewModel.uiState)

        val workout = CompletedWorkout(
            id = testId(20),
            templateId = testId(10),
            name = "Push Day",
            startedAt = Instant.parse("2026-10-04T17:00:00Z"),
            completedAt = Instant.parse("2026-10-04T18:00:00Z"),
            exercises = emptyList()
        )
        workoutsRepository.completedWorkouts.value = listOf(workout)

        assertEquals(HistoryUiState(workouts = listOf(workout)), viewModel.uiState)
    }
}
