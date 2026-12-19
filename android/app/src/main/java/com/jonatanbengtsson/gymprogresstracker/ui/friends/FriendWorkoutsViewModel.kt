package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.FriendWorkoutsResult
import com.jonatanbengtsson.gymprogresstracker.data.FriendsRepository
import kotlinx.coroutines.launch

/** Why a friend's workouts couldn't be fetched, or null if they were. */
@get:StringRes
internal val FriendWorkoutsResult.errorMessage: Int?
    get() = when (this) {
        FriendWorkoutsResult.Success -> null
        FriendWorkoutsResult.NotFriends -> R.string.friend_error_not_friends
        FriendWorkoutsResult.NotLoggedIn -> R.string.friend_error_not_logged_in
        FriendWorkoutsResult.NetworkError -> R.string.friends_error_network
        FriendWorkoutsResult.ServerError -> R.string.friends_error_server
    }

data class FriendWorkoutsUiState(
    val isLoaded: Boolean = false,
    /** Why fetching the workouts failed last time. */
    @StringRes val errorMessage: Int? = null
)

/** Fetches the workouts of the friend [userId] if they aren't in memory, as after Android has restarted the app. */
class FriendWorkoutsViewModel(private val userId: Int, private val friendsRepository: FriendsRepository) : ViewModel() {

    var uiState by mutableStateOf(FriendWorkoutsUiState())
        private set

    init {
        viewModelScope.launch {
            friendsRepository.workouts(userId).collect { workouts ->
                uiState = uiState.copy(isLoaded = workouts != null)
                if (workouts == null) load()
            }
        }
    }

    fun load() {
        uiState = uiState.copy(errorMessage = null)
        viewModelScope.launch {
            val result = friendsRepository.refreshWorkouts(userId)
            uiState = uiState.copy(errorMessage = result.errorMessage)
        }
    }

    companion object {
        fun factory(userId: Int): ViewModelProvider.Factory = viewModelFactory {
            initializer { FriendWorkoutsViewModel(userId, appContainer.friendsRepository) }
        }
    }
}
