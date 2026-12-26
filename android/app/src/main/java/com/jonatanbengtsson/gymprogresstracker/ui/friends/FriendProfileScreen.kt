package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.ui.ConfirmationDialog
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import com.jonatanbengtsson.gymprogresstracker.ui.user.LoggedDays
import com.jonatanbengtsson.gymprogresstracker.ui.user.rememberToday
import java.time.LocalDate
import kotlin.uuid.Uuid

/** What [friend] has logged. [onBack] is also called once the user has removed them as a friend. */
@Composable
fun FriendProfileScreen(
    friend: Friend,
    onBack: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FriendProfileViewModel = viewModel(factory = FriendProfileViewModel.factory(friend.userId))
) {
    LaunchedEffect(viewModel.uiState.isRemoved) {
        if (viewModel.uiState.isRemoved) onBack()
    }

    FriendProfileContent(
        friend = friend,
        uiState = viewModel.uiState,
        today = rememberToday(),
        onBack = onBack,
        onRetry = viewModel::load,
        onRemove = viewModel::removeFriend,
        onWorkoutClick = onWorkoutClick,
        modifier = modifier
    )
}

@Composable
fun FriendProfileContent(
    friend: Friend,
    uiState: FriendProfileUiState,
    today: LocalDate,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.friend_back)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = { confirmRemove = true },
                enabled = !uiState.isRemoving,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.friend_remove))
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(text = friend.fullName, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = friend.username,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()
            val hasLogs = uiState.workoutsByDay != null && uiState.measurementsByDay != null
            if (!hasLogs || uiState.errorMessage != null) FetchStatus(uiState.errorMessage, onRetry)
            if (hasLogs) {
                LoggedDays(uiState.workoutsByDay, uiState.measurementsByDay, today, onWorkoutClick, onMeasurementClick = null)
            }
        }
    }

    if (confirmRemove) {
        ConfirmationDialog(
            title = stringResource(R.string.friend_remove_title, friend.fullName),
            text = stringResource(R.string.friend_remove_text),
            confirmText = stringResource(R.string.friend_remove_confirm),
            dismissText = stringResource(R.string.friend_remove_cancel),
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
            onDismiss = { confirmRemove = false }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FriendProfileContentPreview() {
    GymProgressTrackerTheme {
        FriendProfileContent(
            friend = Friend(2, "bob", "Bob", "Brown"),
            uiState = FriendProfileUiState(
                workoutsByDay = mapOf(LocalDate.of(2026, 10, 5) to emptyList()),
                measurementsByDay = mapOf(LocalDate.of(2026, 10, 9) to emptyList())
            ),
            today = LocalDate.of(2026, 10, 16),
            onBack = {},
            onRetry = {},
            onRemove = {},
            onWorkoutClick = {}
        )
    }
}
