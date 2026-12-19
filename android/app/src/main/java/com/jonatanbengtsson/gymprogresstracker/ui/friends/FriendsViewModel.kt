package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.FriendRequestResult
import com.jonatanbengtsson.gymprogresstracker.data.Friends
import com.jonatanbengtsson.gymprogresstracker.data.FriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.data.SessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import kotlinx.coroutines.launch

data class FriendsUiState(
    val isLoggedIn: Boolean = false,
    /** Null until they have been fetched. */
    val friends: Friends? = null,
    /** True while the friends are being fetched or changed. */
    val isUpdating: Boolean = false,
    /** Why fetching or changing the friends failed last time. */
    @StringRes val errorMessage: Int? = null,
    /** The dialog for adding a friend, or null while it's closed. */
    val addFriend: AddFriendUiState? = null
)

data class AddFriendUiState(
    val isSending: Boolean = false,
    /** Why the last request couldn't be sent. */
    @StringRes val errorMessage: Int? = null
)

class FriendsViewModel(
    sessionRepository: SessionRepository,
    private val friendsRepository: FriendsRepository
) : ViewModel() {

    var uiState by mutableStateOf(FriendsUiState())
        private set

    init {
        viewModelScope.launch {
            friendsRepository.friends.collect { friends -> uiState = uiState.copy(friends = friends) }
        }
        viewModelScope.launch {
            sessionRepository.session.collect { session ->
                uiState = uiState.copy(isLoggedIn = session is SessionState.LoggedIn)
                refresh()
            }
        }
    }

    fun refresh() = update { friendsRepository.refresh() }

    fun acceptRequest(friend: Friend) = update { friendsRepository.acceptRequest(friend.userId) }

    /** Declines the request from [friend], or cancels the one sent to them. */
    fun removeRequest(friend: Friend) = update { friendsRepository.removeFriend(friend.userId) }

    private fun update(change: suspend () -> RefreshResult) {
        if (!uiState.isLoggedIn || uiState.isUpdating) return
        uiState = uiState.copy(isUpdating = true, errorMessage = null)

        viewModelScope.launch {
            val result = change()
            uiState = uiState.copy(
                isUpdating = false,
                errorMessage = when (result) {
                    RefreshResult.NetworkError -> R.string.friends_error_network
                    RefreshResult.ServerError -> R.string.friends_error_server
                    RefreshResult.Success, RefreshResult.NotLoggedIn -> null
                }
            )
        }
    }

    fun openAddFriend() {
        uiState = uiState.copy(addFriend = AddFriendUiState())
    }

    fun closeAddFriend() {
        uiState = uiState.copy(addFriend = null)
    }

    /** Asks the user named [username] to be friends, and closes the dialog once that's done. */
    fun sendRequest(username: String) {
        if (uiState.addFriend?.isSending != false) return
        uiState = uiState.copy(addFriend = AddFriendUiState(isSending = true))

        viewModelScope.launch {
            val errorMessage = when (friendsRepository.sendRequest(username)) {
                FriendRequestResult.UnknownUser -> R.string.add_friend_error_unknown_user
                FriendRequestResult.OwnUsername -> R.string.add_friend_error_own_username
                FriendRequestResult.NetworkError -> R.string.friends_error_network
                FriendRequestResult.ServerError -> R.string.friends_error_server
                FriendRequestResult.Success, FriendRequestResult.NotLoggedIn -> null
            }
            // The dialog may have been closed in the meantime, and then stays closed.
            uiState = uiState.copy(addFriend = errorMessage?.let { uiState.addFriend?.copy(isSending = false, errorMessage = it) })
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { FriendsViewModel(appContainer.sessionRepository, appContainer.friendsRepository) }
        }
    }
}
