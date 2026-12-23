package com.jonatanbengtsson.gymprogresstracker.ui.exercises

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

data class ExercisesUiState(
    /** The global and the user's own exercises, sorted by name, or null until they have been read from disk. */
    val exercises: List<Exercise>? = null,
    /** The ids of the [exercises] that are the user's own, which can be renamed and deleted. */
    val ownExerciseIds: Set<Uuid> = emptySet()
)

class ExercisesViewModel(private val exercisesRepository: ExercisesRepository) : ViewModel() {

    var uiState by mutableStateOf(ExercisesUiState())
        private set

    init {
        viewModelScope.launch {
            exercisesRepository.exercises.collect { exercises -> uiState = uiState.copy(exercises = exercises) }
        }
        viewModelScope.launch {
            exercisesRepository.ownExerciseIds.collect { ids -> uiState = uiState.copy(ownExerciseIds = ids) }
        }
        viewModelScope.launch { exercisesRepository.fetchGlobalIfNoneStored() }
    }

    /** Creates one of the user's own exercises named [name], unless there's one with that name already. */
    fun createExercise(name: String) {
        viewModelScope.launch { exercisesRepository.create(name) }
    }

    /** Renames the user's own exercise [exerciseId], unless another exercise has the name. */
    fun renameExercise(exerciseId: Uuid, name: String) {
        viewModelScope.launch { exercisesRepository.rename(exerciseId, name) }
    }

    /** Deletes the user's own exercise [exerciseId]. Workouts logged with it keep it. */
    fun deleteExercise(exerciseId: Uuid) {
        viewModelScope.launch { exercisesRepository.delete(exerciseId) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ExercisesViewModel(appContainer.exercisesRepository) }
        }
    }
}
