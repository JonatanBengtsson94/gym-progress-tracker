package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class HttpFriendsApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: HttpFriendsApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = ApiClient(server.url("").toString().removeSuffix("/"), FakeSessionRepository(SessionState.LoggedIn("session-123", "alice")))
        api = HttpFriendsApi(client)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `friends and requests are parsed`() = runTest {
        server.enqueue(MockResponse().setBody(contract("get_friends.response.json")))

        val expected = Friends(
            friends = listOf(Friend(2, "bob", "Bob", "Brown")),
            incomingRequests = listOf(Friend(3, "carol", "Carol", "Clark")),
            sentRequests = listOf(Friend(4, "dave", "Dave", "Davis"))
        )
        assertEquals(ApiResult.Success(expected), api.getFriends())
        assertRequest("GET", "/friends")
    }

    @Test
    fun `sendRequest posts the username`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), api.sendRequest("bob"))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/friend-requests", request.path)
        assertEquals(JSONObject(contract("post_friend_requests.request.json")).toKotlin(), JSONObject(request.body.readUtf8()).toKotlin())
    }

    @Test
    fun `acceptRequest puts the friend`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), api.acceptRequest(3))
        assertRequest("PUT", "/friends/3")
    }

    @Test
    fun `removeFriend deletes the friend`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), api.removeFriend(2))
        assertRequest("DELETE", "/friends/2")
    }

    @Test
    fun `getWorkouts gets the friend's workouts`() = runTest {
        server.enqueue(MockResponse().setBody(contract("get_workouts.response.json")))

        val expected = CompletedWorkout(
            id = Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d20"),
            templateId = Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d10"),
            name = "Push Day",
            startedAt = Instant.parse("2026-09-30T17:00:00Z"),
            completedAt = Instant.parse("2026-09-30T18:00:00Z"),
            exercises = listOf(
                WorkoutExercise(
                    Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d01"),
                    "Bench Press (Barbell)",
                    listOf(WorkoutSet(8, 60000), WorkoutSet(6, 62500))
                )
            )
        )
        assertEquals(ApiResult.Success(listOf(expected)), api.getWorkouts(2))
        assertRequest("GET", "/users/2/workouts")
    }

    private fun assertRequest(method: String, path: String) {
        val request = server.takeRequest()
        assertEquals(method, request.method)
        assertEquals(path, request.path)
    }
}
