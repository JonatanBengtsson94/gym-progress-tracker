package com.jonatanbengtsson.gymprogresstracker.ui.exercises

import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.FakeExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ExercisesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val squat = Exercise(testId(1), "Squat (Barbell)")
    private val exercisesRepository = FakeExercisesRepository(listOf(squat))
    private val viewModel by lazy { ExercisesViewModel(exercisesRepository) }

    @Test
    fun `shows the stored exercises, fetching the global ones if none are stored yet`() {
        assertEquals(ExercisesUiState(exercises = listOf(squat)), viewModel.uiState)
        assertEquals(1, exercisesRepository.globalFetches)
    }

    @Test
    fun `the user's own exercises can be created, renamed and deleted`() {
        viewModel.createExercise("Zerchr Squat")
        val created = Exercise(testId(100), "Zerchr Squat")
        assertEquals(ExercisesUiState(listOf(squat, created), setOf(created.id)), viewModel.uiState)

        viewModel.renameExercise(created.id, "Zercher Squat")
        assertEquals(listOf(squat, created.copy(name = "Zercher Squat")), viewModel.uiState.exercises)

        viewModel.deleteExercise(created.id)
        assertEquals(ExercisesUiState(listOf(squat)), viewModel.uiState)
    }
}
