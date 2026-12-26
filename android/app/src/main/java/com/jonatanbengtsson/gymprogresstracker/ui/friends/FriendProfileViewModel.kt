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
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.ui.user.byCompletedDay
import com.jonatanbengtsson.gymprogresstracker.ui.user.byMeasuredDay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.time.LocalDate

data class FriendProfileUiState(
    /**
     * The friend's workouts by the day they were completed on in the device's time zone, newest first, or
     * null until they have been fetched.
     */
    val workoutsByDay: Map<LocalDate, List<CompletedWorkout>>? = null,
    /**
     * The friend's measurements by the day they were taken on in the device's time zone, newest first, or
     * null until they have been fetched.
     */
    val measurementsByDay: Map<LocalDate, List<Measurement>>? = null,
    val isLoading: Boolean = false,
    val isRemoving: Boolean = false,
    /** True once the friendship has ended. */
    val isRemoved: Boolean = false,
    /** Why fetching what the friend has logged or removing the friend failed last time. */
    @StringRes val errorMessage: Int? = null
)

/** Shows the workouts and measurements of the friend [userId], fetched again each time the profile is opened. */
class FriendProfileViewModel(private val userId: Int, private val friendsRepository: FriendsRepository) : ViewModel() {

    var uiState by mutableStateOf(FriendProfileUiState())
        private set

    init {
        viewModelScope.launch {
            friendsRepository.workouts(userId).collect { uiState = uiState.copy(workoutsByDay = it?.byCompletedDay()) }
        }
        viewModelScope.launch {
            friendsRepository.measurements(userId).collect { uiState = uiState.copy(measurementsByDay = it?.byMeasuredDay()) }
        }
        load()
    }

    fun load() {
        if (uiState.isLoading) return
        uiState = uiState.copy(isLoading = true, errorMessage = null)

        viewModelScope.launch {
            val workouts = async { friendsRepository.refreshWorkouts(userId) }
            val measurements = async { friendsRepository.refreshMeasurements(userId) }
            val errorMessage = workouts.await().errorMessage ?: measurements.await().errorMessage
            uiState = uiState.copy(isLoading = false, errorMessage = errorMessage)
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
