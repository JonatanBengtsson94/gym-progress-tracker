package com.jonatanbengtsson.gymprogresstracker.ui.exercises

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import kotlin.uuid.Uuid

@Composable
fun ExercisesScreen(
    onExerciseClick: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExercisesViewModel = viewModel(factory = ExercisesViewModel.Factory)
) {
    ExercisesContent(
        uiState = viewModel.uiState,
        onExerciseClick = onExerciseClick,
        onCreateExercise = viewModel::createExercise,
        onRenameExercise = viewModel::renameExercise,
        onDeleteExercise = viewModel::deleteExercise,
        modifier = modifier
    )
}

/** Every exercise, to open or search for, and a button to create one. A created exercise is scrolled to. */
@Composable
fun ExercisesContent(
    uiState: ExercisesUiState,
    onExerciseClick: (exerciseId: Uuid) -> Unit,
    onCreateExercise: (name: String) -> Unit,
    onRenameExercise: (exerciseId: Uuid, name: String) -> Unit,
    onDeleteExercise: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var nameToScrollTo by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val exercises = uiState.exercises.orEmpty()

    LaunchedEffect(exercises, nameToScrollTo) {
        val index = exercises.indexOfFirst { it.name.equals(nameToScrollTo, ignoreCase = true) }
        if (index >= 0) {
            listState.scrollToItem(index)
            nameToScrollTo = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 16.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.exercises_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            CreateExerciseButton(
                exercises = exercises,
                initialName = query.trim(),
                confirmText = stringResource(R.string.exercises_create_confirm),
                onCreateExercise = {
                    query = ""
                    nameToScrollTo = it
                    onCreateExercise(it)
                }
            )
        }
        if (uiState.exercises != null) {
            ExerciseList(
                exercises = exercises,
                ownExerciseIds = uiState.ownExerciseIds,
                query = query,
                onQueryChange = { query = it },
                onExerciseClick = { onExerciseClick(it.id) },
                onRenameExercise = onRenameExercise,
                onDeleteExercise = onDeleteExercise,
                modifier = Modifier.weight(1f),
                listState = listState
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ExercisesContentPreview() {
    val names = listOf("Bench Press (Barbell)", "Deadlift", "Leg Curl", "Squat (Barbell)", "Zercher Squat")
    val exercises = names.mapIndexed { index, name -> Exercise(Uuid.fromLongs(0, index + 1L), name) }
    GymProgressTrackerTheme {
        ExercisesContent(
            uiState = ExercisesUiState(exercises = exercises, ownExerciseIds = setOf(exercises.last().id)),
            onExerciseClick = {},
            onCreateExercise = {},
            onRenameExercise = { _, _ -> },
            onDeleteExercise = {}
        )
    }
}
