package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.net.HttpURLConnection

/** How asking someone to be friends went. */
enum class FriendRequestResult {
    Success,
    /** Nobody has the username. */
    UnknownUser,
    /** The username is the user's own. */
    OwnUsername,
    NotLoggedIn,
    NetworkError,
    ServerError
}

/** How fetching what a friend has logged went. */
enum class FriendFetchResult {
    Success,
    /** The user isn't a friend, or no longer. */
    NotFriends,
    NotLoggedIn,
    NetworkError,
    ServerError
}

/** The user's friends and what they have logged. It's only kept in memory, so seeing it needs a connection and a session. */
interface FriendsRepository {
    /** The friends and requests as last fetched, or null until they have been. */
    val friends: StateFlow<Friends?>

    /** Fetches [friends]. They're kept as they are if that fails. */
    suspend fun refresh(): RefreshResult

    /**
     * Asks the user named exactly [username] to be friends, or makes them friends if they have already
     * asked, then fetches [friends].
     */
    suspend fun sendRequest(username: String): FriendRequestResult

    /** Accepts the request from user [userId], then fetches [friends]. Only does the latter if they have taken it back. */
    suspend fun acceptRequest(userId: Int): RefreshResult

    /**
     * Ends the friendship with user [userId], declines their request or cancels the one sent to them,
     * then fetches [friends].
     */
    suspend fun removeFriend(userId: Int): RefreshResult

    /** The workouts of the friend [userId] as last fetched, newest first, or null until they have been. */
    fun workouts(userId: Int): Flow<List<CompletedWorkout>?>

    /**
     * Fetches the workouts of the friend [userId]. They're kept as they are if that fails, but forgotten
     * if the user is no longer a friend.
     */
    suspend fun refreshWorkouts(userId: Int): FriendFetchResult

    /** Makes the workouts of the friend [userId] null again, as before they were fetched. */
    fun forgetWorkouts(userId: Int)

    /** The measurements of the friend [userId] as last fetched, newest first, or null until they have been. */
    fun measurements(userId: Int): Flow<List<Measurement>?>

    /** Fetches the measurements of the friend [userId], which are kept or forgotten like in [refreshWorkouts] if that fails. */
    suspend fun refreshMeasurements(userId: Int): FriendFetchResult
}

class ApiFriendsRepository(
    private val api: FriendsApi,
    private val workoutsApi: WorkoutsApi,
    private val measurementsApi: MeasurementsApi
) : FriendsRepository {

    private val _friends = MutableStateFlow<Friends?>(null)
    override val friends: StateFlow<Friends?> = _friends.asStateFlow()

    private val workoutsByUserId = MutableStateFlow(emptyMap<Int, List<CompletedWorkout>>())
    private val measurementsByUserId = MutableStateFlow(emptyMap<Int, List<Measurement>>())

    override suspend fun refresh(): RefreshResult = when (val result = api.getFriends()) {
        is ApiResult.Success -> {
            _friends.value = result.value
            RefreshResult.Success
        }
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }

    override suspend fun sendRequest(username: String): FriendRequestResult = when (val result = api.sendRequest(username)) {
        is ApiResult.Success -> {
            refresh()
            FriendRequestResult.Success
        }
        is ApiResult.Rejected -> when (result.status) {
            HttpURLConnection.HTTP_NOT_FOUND -> FriendRequestResult.UnknownUser
            HttpURLConnection.HTTP_BAD_REQUEST -> FriendRequestResult.OwnUsername
            else -> FriendRequestResult.ServerError
        }
        ApiResult.Unauthorized -> FriendRequestResult.NotLoggedIn
        ApiResult.NetworkError -> FriendRequestResult.NetworkError
        ApiResult.ServerError -> FriendRequestResult.ServerError
    }

    override suspend fun acceptRequest(userId: Int): RefreshResult {
        val result = api.acceptRequest(userId)
        return if (result == ApiResult.Rejected(HttpURLConnection.HTTP_NOT_FOUND)) refresh() else refreshAfter(result)
    }

    override suspend fun removeFriend(userId: Int): RefreshResult {
        val result = api.removeFriend(userId)
        if (result is ApiResult.Success) forget(userId)
        return refreshAfter(result)
    }

    override fun workouts(userId: Int): Flow<List<CompletedWorkout>?> = workoutsByUserId.map { it[userId] }.distinctUntilChanged()

    override suspend fun refreshWorkouts(userId: Int): FriendFetchResult =
        store(userId, workoutsApi.getWorkoutsOf(listOf(userId)), workoutsByUserId)

    override fun forgetWorkouts(userId: Int) = workoutsByUserId.update { it - userId }

    override fun measurements(userId: Int): Flow<List<Measurement>?> = measurementsByUserId.map { it[userId] }.distinctUntilChanged()

    override suspend fun refreshMeasurements(userId: Int): FriendFetchResult =
        store(userId, measurementsApi.getMeasurementsOf(listOf(userId)), measurementsByUserId)

    /** Puts what was [fetched] about the friend [userId] in [byUserId], or forgets the friend if they no longer are one. */
    private fun <T> store(
        userId: Int,
        fetched: ApiResult<List<LoggedBy<T>>>,
        byUserId: MutableStateFlow<Map<Int, List<T>>>
    ): FriendFetchResult = when (fetched) {
        is ApiResult.Success -> {
            byUserId.update { it + (userId to fetched.value.map { logged -> logged.value }) }
            FriendFetchResult.Success
        }
        ApiResult.Rejected(HttpURLConnection.HTTP_FORBIDDEN) -> {
            forget(userId)
            FriendFetchResult.NotFriends
        }
        ApiResult.Unauthorized -> FriendFetchResult.NotLoggedIn
        ApiResult.NetworkError -> FriendFetchResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> FriendFetchResult.ServerError
    }

    private fun forget(userId: Int) {
        forgetWorkouts(userId)
        measurementsByUserId.update { it - userId }
    }

    private suspend fun refreshAfter(change: ApiResult<Unit>): RefreshResult = when (change) {
        is ApiResult.Success -> refresh()
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }
}
