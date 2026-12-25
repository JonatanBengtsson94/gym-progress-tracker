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
import com.jonatanbengtsson.gymprogresstracker.data.ApiResult
import com.jonatanbengtsson.gymprogresstracker.data.FeedEntry
import com.jonatanbengtsson.gymprogresstracker.data.FeedRepository
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.FriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.data.SessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.time.Instant

data class FeedUiState(
    val isLoggedIn: Boolean = false,
    /** What the friends have logged, newest first, or null until it has been fetched. */
    val entries: List<FeedEntry>? = null,
    /** The time the entries after [entries] go on from, or null if there are no more. */
    val moreUntil: Instant? = null,
    /** True while the newest entries are being fetched. */
    val isRefreshing: Boolean = false,
    /** Why fetching the newest entries failed last time. */
    @StringRes val errorMessage: Int? = null,
    /** Why fetching the entries after [entries] failed last time. */
    @StringRes val moreErrorMessage: Int? = null
)

/** Shows what the user's friends have logged, fetched again when who they are changes. */
class FeedViewModel(
    sessionRepository: SessionRepository,
    private val friendsRepository: FriendsRepository,
    private val feedRepository: FeedRepository
) : ViewModel() {

    var uiState by mutableStateOf(FeedUiState())
        private set

    private var fetching: Job? = null

    /** Whose entries are shown or being fetched. */
    private var friends = emptyList<Friend>()

    init {
        viewModelScope.launch {
            combine(sessionRepository.session, friendsRepository.friends) { session, friends ->
                (session is SessionState.LoggedIn) to friends?.friends.orEmpty()
            }.distinctUntilChanged().collect { (isLoggedIn, newFriends) ->
                if (!isLoggedIn) {
                    fetching?.cancel()
                    uiState = FeedUiState()
                } else if (!uiState.isLoggedIn) {
                    uiState = uiState.copy(isLoggedIn = true)
                    refresh()
                } else if (newFriends != friends) {
                    startOver { fetchNewest(newFriends) }
                }
            }
        }
    }

    /**
     * Starts over with the newest entries, of those who are friends now. The ones shown are kept until
     * then, or if it fails.
     */
    fun refresh() {
        if (!uiState.isLoggedIn) return
        startOver {
            when (val result = friendsRepository.refresh()) {
                RefreshResult.Success -> fetchNewest(friendsRepository.friends.value?.friends.orEmpty())
                else -> uiState = uiState.copy(isRefreshing = false, errorMessage = result.errorMessage)
            }
        }
    }

    private fun startOver(fetch: suspend () -> Unit) {
        fetching?.cancel()
        uiState = uiState.copy(isRefreshing = true, errorMessage = null, moreErrorMessage = null)
        fetching = viewModelScope.launch { fetch() }
    }

    private suspend fun fetchNewest(friends: List<Friend>) {
        this.friends = friends
        val result = feedRepository.getPage(friends, until = null)
        uiState = uiState.copy(isRefreshing = false, errorMessage = result.errorMessage)
        if (result is ApiResult.Success) {
            uiState = uiState.copy(entries = result.value.entries, moreUntil = result.value.moreUntil)
        }
    }

    /** Fetches the entries after the ones shown, unless something is being fetched already. */
    fun loadMore() {
        val until = uiState.moreUntil ?: return
        if (fetching?.isActive == true) return
        uiState = uiState.copy(moreErrorMessage = null)

        fetching = viewModelScope.launch {
            val result = feedRepository.getPage(friends, until)
            if (result == ApiResult.Rejected(HttpURLConnection.HTTP_FORBIDDEN)) {
                // Someone has ended the friendship.
                refresh()
                return@launch
            }
            uiState = uiState.copy(moreErrorMessage = result.errorMessage)
            if (result is ApiResult.Success) {
                uiState = uiState.copy(
                    // The last entries shown can be on the next page too.
                    entries = (uiState.entries.orEmpty() + result.value.entries).distinctBy { it.key },
                    moreUntil = result.value.moreUntil
                )
            }
        }
    }

    /**
     * Has the workouts of the friend [friendId] fetched when one is opened. Those in memory can be from
     * before it was logged or edited.
     */
    fun prepareToOpenWorkout(friendId: Int) = friendsRepository.forgetWorkouts(friendId)

    companion object {
        val Factory = viewModelFactory {
            initializer { FeedViewModel(appContainer.sessionRepository, appContainer.friendsRepository, appContainer.feedRepository) }
        }
    }
}

/** Why fetching failed, or null if it didn't or only a login is missing. */
@get:StringRes
private val ApiResult<*>.errorMessage: Int?
    get() = when (this) {
        is ApiResult.Success, ApiResult.Unauthorized -> null
        ApiResult.NetworkError -> R.string.friends_error_network
        ApiResult.ServerError, is ApiResult.Rejected -> R.string.friends_error_server
    }

/** Why fetching the friends failed, or null if it didn't or only a login is missing. */
@get:StringRes
private val RefreshResult.errorMessage: Int?
    get() = when (this) {
        RefreshResult.Success, RefreshResult.NotLoggedIn -> null
        RefreshResult.NetworkError -> R.string.friends_error_network
        RefreshResult.ServerError -> R.string.friends_error_server
    }
