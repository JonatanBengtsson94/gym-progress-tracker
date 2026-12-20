package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/**
 * Shows [content] once the workouts of the friend [friendId] are in memory, and how fetching them goes
 * until then. Without a [friendId] the content is about the user's own workouts, and shown right away.
 */
@Composable
fun FriendWorkoutsLoader(friendId: Int?, onBack: () -> Unit, content: @Composable () -> Unit) {
    if (friendId == null) {
        content()
        return
    }
    val viewModel: FriendWorkoutsViewModel = viewModel(factory = FriendWorkoutsViewModel.factory(friendId))
    if (viewModel.uiState.isLoaded) {
        content()
    } else {
        FriendWorkoutsLoading(errorMessage = viewModel.uiState.errorMessage, onRetry = viewModel::load, onBack = onBack)
    }
}

@Composable
private fun FriendWorkoutsLoading(errorMessage: Int?, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.friend_back)
            )
        }
        FriendWorkoutsStatus(errorMessage, onRetry, Modifier.padding(horizontal = 24.dp))
    }
}

/** That a friend's workouts are being fetched, or [errorMessage] if that failed. */
@Composable
internal fun FriendWorkoutsStatus(errorMessage: Int?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (errorMessage == null) {
            CircularProgressIndicator()
        } else {
            Text(
                text = stringResource(errorMessage),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.friend_retry)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun FriendWorkoutsLoadingPreview() {
    GymProgressTrackerTheme {
        FriendWorkoutsLoading(errorMessage = null, onRetry = {}, onBack = {})
    }
}

@Preview(showBackground = true)
@Composable
fun FriendWorkoutsLoadingErrorPreview() {
    GymProgressTrackerTheme {
        FriendWorkoutsLoading(errorMessage = R.string.friends_error_network, onRetry = {}, onBack = {})
    }
}
