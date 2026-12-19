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
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.ui.user.byCompletedDay
import kotlinx.coroutines.launch
import java.time.LocalDate

data class FriendProfileUiState(
    /** The friend's workouts, newest first, or null until they have been fetched. */
    val workouts: List<CompletedWorkout>? = null,
    val isLoading: Boolean = false,
    val isRemoving: Boolean = false,
    /** True once the friendship has ended. */
    val isRemoved: Boolean = false,
    /** Why fetching the workouts or removing the friend failed last time. */
    @StringRes val errorMessage: Int? = null
) {
    val workoutsByDay: Map<LocalDate, List<CompletedWorkout>> = workouts.orEmpty().byCompletedDay()
}

/** Shows the workouts of the friend [userId], fetched again each time the profile is opened. */
class FriendProfileViewModel(private val userId: Int, private val friendsRepository: FriendsRepository) : ViewModel() {

    var uiState by mutableStateOf(FriendProfileUiState())
        private set

    init {
        viewModelScope.launch {
            friendsRepository.workouts(userId).collect { workouts -> uiState = uiState.copy(workouts = workouts) }
        }
        load()
    }

    fun load() {
        if (uiState.isLoading) return
        uiState = uiState.copy(isLoading = true, errorMessage = null)

        viewModelScope.launch {
            val result = friendsRepository.refreshWorkouts(userId)
            uiState = uiState.copy(isLoading = false, errorMessage = result.errorMessage)
        }
    }

    fun removeFriend() {
        if (uiState.isRemoving) return
        uiState = uiState.copy(isRemoving = true, errorMessage = null)

        viewModelScope.launch {
            val result = friendsRepository.removeFriend(userId)
            uiState = uiState.copy(
                isRemoving = false,
                isRemoved = result == RefreshResult.Success,
                errorMessage = when (result) {
                    RefreshResult.Success -> null
                    RefreshResult.NotLoggedIn -> R.string.friend_error_not_logged_in
                    RefreshResult.NetworkError -> R.string.friends_error_network
                    RefreshResult.ServerError -> R.string.friends_error_server
                }
            )
        }
    }

    companion object {
        fun factory(userId: Int): ViewModelProvider.Factory = viewModelFactory {
            initializer { FriendProfileViewModel(userId, appContainer.friendsRepository) }
        }
    }
}
