package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Records each call. Fetching or changing the friends suspends until the test completes [updateResult],
 * each request sent until it completes [requestResult], and fetching workouts and measurements until it
 * completes [workoutsResult] and [measurementsResult].
 */
class FakeFriendsRepository : FriendsRepository {

    override val friends = MutableStateFlow<Friends?>(null)
    var updateResult = CompletableDeferred<RefreshResult>()
    var requestResult = CompletableDeferred<FriendRequestResult>()
    var workoutsResult = CompletableDeferred<FriendFetchResult>()
    var measurementsResult = CompletableDeferred<FriendFetchResult>()

    /** The workouts of every friend. */
    val workouts = MutableStateFlow<List<CompletedWorkout>?>(null)

    /** The measurements of every friend. */
    val measurements = MutableStateFlow<List<Measurement>?>(null)
    val calls = mutableListOf<String>()

    override suspend fun refresh(): RefreshResult {
        calls += "refresh"
        return updateResult.await()
    }

    override suspend fun sendRequest(username: String): FriendRequestResult {
        calls += "request $username"
        return requestResult.await()
    }

    override suspend fun acceptRequest(userId: Int): RefreshResult {
        calls += "accept $userId"
        return updateResult.await()
    }

    override suspend fun removeFriend(userId: Int): RefreshResult {
        calls += "remove $userId"
        return updateResult.await()
    }

    override fun workouts(userId: Int) = workouts

    override suspend fun refreshWorkouts(userId: Int): FriendFetchResult {
        calls += "workouts $userId"
        return workoutsResult.await()
    }

    override fun forgetWorkouts(userId: Int) {
        calls += "forget $userId"
        workouts.value = null
    }

    override fun measurements(userId: Int) = measurements

    override suspend fun refreshMeasurements(userId: Int): FriendFetchResult {
        calls += "measurements $userId"
        return measurementsResult.await()
    }
}
