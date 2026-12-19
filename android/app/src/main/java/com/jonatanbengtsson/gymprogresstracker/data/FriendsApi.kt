package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject

/** Another user, who is a friend or has a pending friend request from or to the user. */
@Serializable
data class Friend(val userId: Int, val username: String, val firstName: String, val lastName: String) {
    val fullName: String get() = "$firstName $lastName"
}

/** Everyone the user is friends with or has a pending request with, each list sorted by name. */
data class Friends(
    val friends: List<Friend> = emptyList(),
    /** Who has asked the user to be friends. */
    val incomingRequests: List<Friend> = emptyList(),
    /** Who the user has asked. */
    val sentRequests: List<Friend> = emptyList()
)

interface FriendsApi {
    suspend fun getFriends(): ApiResult<Friends>

    /**
     * Asks the user named exactly [username] to be friends, or makes them friends if they have already
     * asked. No such user is [ApiResult.Rejected] with 404, and the user's own name with 400.
     */
    suspend fun sendRequest(username: String): ApiResult<Unit>

    /** Accepts the request from user [userId]. [ApiResult.Rejected] with 404 if they have taken it back. */
    suspend fun acceptRequest(userId: Int): ApiResult<Unit>

    /** Ends the friendship with user [userId], declines their request or cancels the one sent to them. */
    suspend fun removeFriend(userId: Int): ApiResult<Unit>

    /** Lists the workouts of the friend [userId], newest first. [ApiResult.Rejected] with 403 if they aren't a friend. */
    suspend fun getWorkouts(userId: Int): ApiResult<List<CompletedWorkout>>
}

class HttpFriendsApi(private val client: ApiClient) : FriendsApi {

    override suspend fun getFriends(): ApiResult<Friends> = client.send("GET", "/friends") { json ->
        Friends(
            friends = parseFriends(json.getJSONArray("friends")),
            incomingRequests = parseFriends(json.getJSONArray("incoming_requests")),
            sentRequests = parseFriends(json.getJSONArray("sent_requests"))
        )
    }

    override suspend fun sendRequest(username: String): ApiResult<Unit> =
        client.send("POST", "/friend-requests", JSONObject().put("user_name", username)) {}

    override suspend fun acceptRequest(userId: Int): ApiResult<Unit> = client.send("PUT", "/friends/$userId") {}

    override suspend fun removeFriend(userId: Int): ApiResult<Unit> = client.send("DELETE", "/friends/$userId") {}

    override suspend fun getWorkouts(userId: Int): ApiResult<List<CompletedWorkout>> =
        client.send("GET", "/users/$userId/workouts", parse = ::parseWorkouts)

    private fun parseFriends(json: JSONArray): List<Friend> = json.objects().map { user ->
        Friend(
            userId = user.getInt("user_id"),
            username = user.getString("user_name"),
            firstName = user.getString("first_name"),
            lastName = user.getString("last_name")
        )
    }
}
