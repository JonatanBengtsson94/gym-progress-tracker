package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.Friends
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/** The user's friends and friend requests on a screen of their own. */
@Composable
fun FriendsScreen(onFriendClick: (Friend) -> Unit, modifier: Modifier = Modifier) {
    FriendsSection(
        onFriendClick = onFriendClick,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    )
}

/** The user's friends and friend requests, fetched each time this is shown. */
@Composable
fun FriendsSection(
    onFriendClick: (Friend) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FriendsViewModel = viewModel(factory = FriendsViewModel.Factory)
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    FriendsContent(
        uiState = viewModel.uiState,
        onAddFriend = viewModel::openAddFriend,
        onAcceptRequest = viewModel::acceptRequest,
        onRemoveRequest = viewModel::removeRequest,
        onFriendClick = onFriendClick,
        modifier = modifier
    )

    viewModel.uiState.addFriend?.let {
        AddFriendDialog(uiState = it, onSend = viewModel::sendRequest, onDismiss = viewModel::closeAddFriend)
    }
}

@Composable
fun FriendsContent(
    uiState: FriendsUiState,
    onAddFriend: () -> Unit,
    onAcceptRequest: (Friend) -> Unit,
    onRemoveRequest: (Friend) -> Unit,
    onFriendClick: (Friend) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.friends_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (uiState.isLoggedIn) {
                TextButton(onClick = onAddFriend) { Text(stringResource(R.string.friends_add)) }
            }
        }
        if (!uiState.isLoggedIn) {
            SecondaryText(stringResource(R.string.friends_not_logged_in))
            return@Column
        }
        if (uiState.errorMessage != null) {
            Text(
                text = stringResource(uiState.errorMessage),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (uiState.friends == null) {
            if (uiState.isUpdating) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            FriendLists(uiState.friends, canChange = !uiState.isUpdating, onAcceptRequest, onRemoveRequest, onFriendClick)
        }
    }
}

/** The incoming requests, which wait for an answer, above the friends and the sent requests. */
@Composable
private fun FriendLists(
    friends: Friends,
    canChange: Boolean,
    onAcceptRequest: (Friend) -> Unit,
    onRemoveRequest: (Friend) -> Unit,
    onFriendClick: (Friend) -> Unit
) {
    if (friends == Friends()) SecondaryText(stringResource(R.string.friends_empty))

    friends.incomingRequests.forEach { friend ->
        key(friend.userId) {
            FriendRow(friend, status = stringResource(R.string.friends_incoming_request)) {
                TextButton(onClick = { onRemoveRequest(friend) }, enabled = canChange) {
                    Text(stringResource(R.string.friends_decline))
                }
                TextButton(onClick = { onAcceptRequest(friend) }, enabled = canChange) {
                    Text(stringResource(R.string.friends_accept))
                }
            }
        }
    }
    friends.friends.forEach { friend ->
        key(friend.userId) { FriendRow(friend, status = friend.username, onClick = { onFriendClick(friend) }) }
    }
    friends.sentRequests.forEach { friend ->
        key(friend.userId) {
            FriendRow(friend, status = stringResource(R.string.friends_sent_request)) {
                TextButton(onClick = { onRemoveRequest(friend) }, enabled = canChange) {
                    Text(stringResource(R.string.friends_cancel_request))
                }
            }
        }
    }
}

/** The friend's name above [status], with [actions] at the end. Without [onClick] only the actions can be tapped. */
@Composable
private fun FriendRow(friend: Friend, status: String, onClick: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = friend.fullName, style = MaterialTheme.typography.bodyLarge)
            SecondaryText(status)
        }
        actions()
    }
}

@Composable
private fun SecondaryText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview(showBackground = true)
@Composable
fun FriendsContentPreview() {
    GymProgressTrackerTheme {
        FriendsContent(
            uiState = FriendsUiState(
                isLoggedIn = true,
                friends = Friends(
                    friends = listOf(Friend(2, "bob", "Bob", "Brown")),
                    incomingRequests = listOf(Friend(3, "carol", "Carol", "Clark")),
                    sentRequests = listOf(Friend(4, "dave", "Dave", "Davis"))
                )
            ),
            onAddFriend = {},
            onAcceptRequest = {},
            onRemoveRequest = {},
            onFriendClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FriendsContentEmptyPreview() {
    GymProgressTrackerTheme {
        FriendsContent(
            uiState = FriendsUiState(isLoggedIn = true, friends = Friends()),
            onAddFriend = {},
            onAcceptRequest = {},
            onRemoveRequest = {},
            onFriendClick = {}
        )
    }
}
