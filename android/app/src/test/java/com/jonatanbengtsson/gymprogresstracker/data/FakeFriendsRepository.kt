package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Records each call. Fetching or changing the friends suspends until the test completes [updateResult],
 * and each request sent until it completes [requestResult].
 */
class FakeFriendsRepository : FriendsRepository {

    override val friends = MutableStateFlow<Friends?>(null)
    var updateResult = CompletableDeferred<RefreshResult>()
    var requestResult = CompletableDeferred<FriendRequestResult>()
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
}
