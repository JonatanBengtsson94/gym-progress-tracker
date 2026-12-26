package com.jonatanbengtsson.liftnotes.data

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

class HttpWorkoutsApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: HttpWorkoutsApi

    private val workoutId = Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d20")
    private val templateId = Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d10")
    private val workout = FinishedWorkout(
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

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = ApiClient(server.url("").toString().removeSuffix("/"), FakeSessionRepository(SessionState.LoggedIn("session-123", 1, "alice")))
        api = HttpWorkoutsApi(client)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `putWorkout puts a workout under its template to its id`() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(contract("workout.response.json")))

        assertEquals(ApiResult.Success(Unit), api.putWorkout(workoutId, templateId, workout))

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/workouts/$workoutId", request.path)
        assertEquals(JSONObject(contract("put_workout.request.json")).toKotlin(), JSONObject(request.body.readUtf8()).toKotlin())
    }

    @Test
    fun `getWorkouts lists the user's workouts`() = runTest {
        server.enqueue(MockResponse().setBody(contract("get_workouts.response.json")))

        val expected = CompletedWorkout(workoutId, templateId, "Push Day", workout.startedAt, workout.completedAt, workout.exercises)
        assertEquals(ApiResult.Success(listOf(expected)), api.getWorkouts())

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/workouts?user_id=1", request.path)
    }

    @Test
    fun `getWorkoutsOf lists some of the users' workouts and whose they are`() = runTest {
        repeat(3) { server.enqueue(MockResponse().setBody(contract("get_workouts.response.json"))) }

        val expected = CompletedWorkout(workoutId, templateId, "Push Day", workout.startedAt, workout.completedAt, workout.exercises)
        assertEquals(ApiResult.Success(listOf(LoggedBy(1, expected))), api.getWorkoutsOf(listOf(1, 2), until = null, limit = 30))
        assertEquals("/workouts?user_id=1&user_id=2&limit=30", server.takeRequest().path)

        api.getWorkoutsOf(listOf(1), until = Instant.parse("2026-09-30T18:00:00.123456Z"), limit = 30)
        assertEquals("/workouts?user_id=1&until=2026-09-30T18:00:00.123456Z&limit=30", server.takeRequest().path)

        api.getWorkoutsOf(listOf(2))
        assertEquals("/workouts?user_id=2", server.takeRequest().path)
    }

    @Test
    fun `workouts that don't say whose they are aren't taken for a friend's`() = runTest {
        val json = JSONObject(contract("get_workouts.response.json"))
        json.getJSONArray("workouts").getJSONObject(0).remove("user_id")
        server.enqueue(MockResponse().setBody(json.toString()))

        assertEquals(ApiResult.ServerError, api.getWorkoutsOf(listOf(2)))
    }

    @Test
    fun `workouts listed without exercises have none`() = runTest {
        val json = JSONObject(contract("get_workouts.response.json"))
        json.getJSONArray("workouts").getJSONObject(0).remove("exercises")
        server.enqueue(MockResponse().setBody(json.toString()))

        val expected = CompletedWorkout(workoutId, templateId, "Push Day", workout.startedAt, workout.completedAt, emptyList())
        assertEquals(ApiResult.Success(listOf(expected)), api.getWorkouts())
    }

    @Test
    fun `a rejected workout is a rejection`() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("Invalid request body"))

        assertEquals(ApiResult.Rejected(400), api.putWorkout(workoutId, templateId, workout))
    }

    @Test
    fun `deleteWorkout deletes the workout`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), api.deleteWorkout(workoutId))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/workouts/$workoutId", request.path)
    }
}
