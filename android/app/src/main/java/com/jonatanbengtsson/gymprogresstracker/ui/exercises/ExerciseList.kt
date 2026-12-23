package com.jonatanbengtsson.gymprogresstracker.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import kotlin.uuid.Uuid

/**
 * The [exercises] that match [query], below a field to change it. Those in [ownExerciseIds] have a menu to
 * rename and delete them. Those in [addedExerciseIds] are greyed out and can't be clicked.
 */
@Composable
internal fun ExerciseList(
    exercises: List<Exercise>,
    ownExerciseIds: Set<Uuid>,
    query: String,
    onQueryChange: (String) -> Unit,
    onExerciseClick: (Exercise) -> Unit,
    onRenameExercise: (exerciseId: Uuid, name: String) -> Unit,
    onDeleteExercise: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    addedExerciseIds: Set<Uuid> = emptySet(),
    listState: LazyListState = rememberLazyListState()
) {
    // Kept as text, since a Uuid can't be saved in instance state.
    var exerciseIdToRename by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseIdToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val matchingExercises = remember(exercises, query) { exercises.filter { it.matches(query) } }
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
            placeholder = { Text(stringResource(R.string.workout_search_exercises)) },
            leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.workout_search_clear)
                        )
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() })
        )
        HorizontalDivider()

        LazyColumn(
            modifier = Modifier.weight(1f).imePadding(),
            state = listState,
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            when {
                exercises.isEmpty() -> item {
                    Text(
                        text = stringResource(R.string.workout_no_exercises),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
                matchingExercises.isEmpty() && query.isNotBlank() -> item {
                    Text(
                        text = stringResource(R.string.workout_search_no_results, query.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
                // Keys must be saveable in instance state, which a Uuid isn't.
                else -> items(matchingExercises, key = { it.id.toString() }) { exercise ->
                    ExerciseRow(
                        exercise = exercise,
                        added = exercise.id in addedExerciseIds,
                        isOwn = exercise.id in ownExerciseIds,
                        onClick = { onExerciseClick(exercise) },
                        onRename = { exerciseIdToRename = exercise.id.toString() },
                        onDelete = { exerciseIdToDelete = exercise.id.toString() }
                    )
                }
            }
        }
    }

    exercises.find { it.id.toString() == exerciseIdToRename }?.let { exercise ->
        ExerciseNameDialog(
            title = stringResource(R.string.rename_exercise_title),
            confirmText = stringResource(R.string.rename_exercise_confirm),
            initialName = exercise.name,
            isTaken = { name -> exercises.any { it.id != exercise.id && it.name.equals(name, ignoreCase = true) } },
            onConfirm = {
                exerciseIdToRename = null
                onRenameExercise(exercise.id, it)
            },
            onDismiss = { exerciseIdToRename = null }
        )
    }

    exercises.find { it.id.toString() == exerciseIdToDelete }?.let { exercise ->
        AlertDialog(
            onDismissRequest = { exerciseIdToDelete = null },
            title = { Text(stringResource(R.string.delete_exercise_title, exercise.name)) },
            text = { Text(stringResource(R.string.delete_exercise_text)) },
            confirmButton = {
                TextButton(onClick = {
                    exerciseIdToDelete = null
                    onDeleteExercise(exercise.id)
                }) {
                    Text(stringResource(R.string.delete_exercise_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { exerciseIdToDelete = null }) {
                    Text(stringResource(R.string.delete_exercise_cancel))
                }
            }
        )
    }
}

/**
 * Asks for the name of a new exercise, starting from [initialName], when clicked. It can't be one that any of
 * [exercises] has. [confirmText] is on the button that creates it.
 */
@Composable
internal fun CreateExerciseButton(
    exercises: List<Exercise>,
    initialName: String,
    confirmText: String,
    onCreateExercise: (name: String) -> Unit
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }

    TextButton(onClick = { showDialog = true }) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(R.string.workout_create_exercise),
            modifier = Modifier.padding(start = 8.dp)
        )
    }

    if (showDialog) {
        ExerciseNameDialog(
            title = stringResource(R.string.create_exercise_title),
            confirmText = confirmText,
            initialName = initialName,
            isTaken = { name -> exercises.any { it.name.equals(name, ignoreCase = true) } },
            onConfirm = {
                showDialog = false
                onCreateExercise(it)
            },
            onDismiss = { showDialog = false }
        )
    }
}

/** True when every word of [query] appears in the name, ignoring case and word order. */
internal fun Exercise.matches(query: String): Boolean =
    query.split(' ').filter { it.isNotBlank() }.all { name.contains(it, ignoreCase = true) }

/** An [added] exercise is greyed out and can't be clicked. One of the user's own has a menu to rename and delete it. */
@Composable
private fun ExerciseRow(
    exercise: Exercise,
    added: Boolean,
    isOwn: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    // Material's standard opacity for disabled content.
    val contentColor = if (added) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !added, onClick = onClick)
            .padding(start = 24.dp, end = if (isOwn) 8.dp else 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = exercise.name,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp)
        )
        if (added) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = stringResource(R.string.workout_exercise_added),
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
        }
        if (isOwn) ExerciseMenu(exerciseName = exercise.name, onRename = onRename, onDelete = onDelete)
    }
}

@Composable
private fun ExerciseMenu(exerciseName: String, onRename: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.exercise_menu, exerciseName)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.exercise_menu_rename)) },
                onClick = {
                    expanded = false
                    onRename()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.exercise_menu_delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }
}
