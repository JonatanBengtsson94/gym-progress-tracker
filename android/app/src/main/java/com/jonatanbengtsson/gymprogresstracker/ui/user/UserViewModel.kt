package com.jonatanbengtsson.gymprogresstracker.ui.user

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
import com.jonatanbengtsson.gymprogresstracker.data.AutoSyncState
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.SessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import com.jonatanbengtsson.gymprogresstracker.data.SyncResult
import com.jonatanbengtsson.gymprogresstracker.data.owner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class UserUiState(
    /** Who the device belongs to, or null if nobody has logged in on it yet. */
    val username: String? = null,
    val isLoggedIn: Boolean = false,
    /** How many changes on the device haven't been synced to the server yet. */
    val pendingChanges: Int = 0,
    /** The completed workouts by the day they were completed on in the device's time zone, newest first. */
    val workoutsByDay: Map<LocalDate, List<CompletedWorkout>> = emptyMap(),
    /** The measurements by the day they were taken in the device's time zone, newest first. */
    val measurementsByDay: Map<LocalDate, List<Measurement>> = emptyMap(),
    val isSyncing: Boolean = false,
    /** Why the last sync failed, or null if it didn't. */
    @StringRes val syncErrorMessage: Int? = null
)

/** Who is logged in, how syncing is going, and the completed workouts and measurements. Syncing itself happens on its own. */
class UserViewModel(
    sessionRepository: SessionRepository,
    completedWorkouts: Flow<List<CompletedWorkout>>,
    measurements: Flow<List<Measurement>>,
    pendingChanges: Flow<Int>,
    syncState: Flow<AutoSyncState>
) : ViewModel() {

    var uiState by mutableStateOf(UserUiState())
        private set

    init {
        viewModelScope.launch {
            sessionRepository.session.collect { session ->
                uiState = uiState.copy(username = session.owner, isLoggedIn = session is SessionState.LoggedIn)
            }
        }
        viewModelScope.launch {
            pendingChanges.collect { count -> uiState = uiState.copy(pendingChanges = count) }
        }
        viewModelScope.launch {
            completedWorkouts.collect { workouts -> uiState = uiState.copy(workoutsByDay = workouts.byCompletedDay()) }
        }
        viewModelScope.launch {
            measurements.collect { all ->
                val zone = ZoneId.systemDefault()
                uiState = uiState.copy(measurementsByDay = all.groupBy { it.measuredAt.atZone(zone).toLocalDate() })
            }
        }
        viewModelScope.launch {
            syncState.collect { state ->
                uiState = uiState.copy(
                    isSyncing = state.isSyncing,
                    syncErrorMessage = when (state.lastResult) {
                        SyncResult.NetworkError -> R.string.user_sync_error_network
                        SyncResult.ServerError -> R.string.user_sync_error_server
                        SyncResult.Success, SyncResult.NotLoggedIn, null -> null
                    }
                )
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                UserViewModel(
                    appContainer.sessionRepository,
                    appContainer.workoutsRepository.completedWorkouts,
                    appContainer.measurementsRepository.measurements,
                    appContainer.syncRepository.pendingCount,
                    appContainer.autoSync.state
                )
            }
        }
    }
}
