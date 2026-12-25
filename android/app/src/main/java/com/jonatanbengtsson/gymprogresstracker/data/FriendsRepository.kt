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

/** How fetching a friend's workouts went. */
enum class FriendWorkoutsResult {
    Success,
    /** The user isn't a friend, or no longer. */
    NotFriends,
    NotLoggedIn,
    NetworkError,
    ServerError
}

/** The user's friends and their workouts. They're only kept in memory, so seeing them needs a connection and a session. */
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
    suspend fun refreshWorkouts(userId: Int): FriendWorkoutsResult

    /** Makes the workouts of the friend [userId] null again, as before they were fetched. */
    fun forgetWorkouts(userId: Int)
}

class ApiFriendsRepository(private val api: FriendsApi, private val workoutsApi: WorkoutsApi) : FriendsRepository {

    private val _friends = MutableStateFlow<Friends?>(null)
    override val friends: StateFlow<Friends?> = _friends.asStateFlow()

    private val workoutsByUserId = MutableStateFlow(emptyMap<Int, List<CompletedWorkout>>())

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
        if (result is ApiResult.Success) forgetWorkouts(userId)
        return refreshAfter(result)
    }

    override fun workouts(userId: Int): Flow<List<CompletedWorkout>?> = workoutsByUserId.map { it[userId] }.distinctUntilChanged()

    override suspend fun refreshWorkouts(userId: Int): FriendWorkoutsResult = when (val result = workoutsApi.getWorkoutsOf(listOf(userId))) {
        is ApiResult.Success -> {
            workoutsByUserId.update { it + (userId to result.value.map { workout -> workout.value }) }
            FriendWorkoutsResult.Success
        }
        ApiResult.Rejected(HttpURLConnection.HTTP_FORBIDDEN) -> {
            forgetWorkouts(userId)
            FriendWorkoutsResult.NotFriends
        }
        ApiResult.Unauthorized -> FriendWorkoutsResult.NotLoggedIn
        ApiResult.NetworkError -> FriendWorkoutsResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> FriendWorkoutsResult.ServerError
    }

    override fun forgetWorkouts(userId: Int) = workoutsByUserId.update { it - userId }

    private suspend fun refreshAfter(change: ApiResult<Unit>): RefreshResult = when (change) {
        is ApiResult.Success -> refresh()
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }
}
