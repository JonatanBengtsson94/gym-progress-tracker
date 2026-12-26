package com.jonatanbengtsson.liftnotes.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import kotlin.uuid.Uuid

/** A workout as it was logged, with [name] being the name of the template it's logged under. */
data class FinishedWorkout(
    val name: String,
    val startedAt: Instant,
    val completedAt: Instant,
    val exercises: List<WorkoutExercise>
)

/** A completed workout, with [name] being the name of the template it's logged under. */
data class CompletedWorkout(
    val id: Uuid,
    val templateId: Uuid,
    val name: String,
    val startedAt: Instant,
    val completedAt: Instant,
    val exercises: List<WorkoutExercise>
)

interface WorkoutsApi {
    /** Lists the user's workouts, newest first. */
    suspend fun getWorkouts(): ApiResult<List<CompletedWorkout>>

    /**
     * Lists the workouts of the users [userIds], newest first: at most [limit], leaving out those
     * completed after [until], if they aren't null. [ApiResult.Rejected] with 403 if one of the users
     * isn't a friend.
     */
    suspend fun getWorkoutsOf(
        userIds: Collection<Int>,
        until: Instant? = null,
        limit: Int? = null
    ): ApiResult<List<LoggedBy<CompletedWorkout>>>

    /**
     * Makes the user's workout [workoutId] match [workout], creating it under the template [templateId]
     * if it doesn't exist yet, so sending the same workout again changes nothing.
     */
    suspend fun putWorkout(workoutId: Uuid, templateId: Uuid, workout: FinishedWorkout): ApiResult<Unit>

    /** Deletes the user's workout [workoutId], if there is one. */
    suspend fun deleteWorkout(workoutId: Uuid): ApiResult<Unit>
}

class HttpWorkoutsApi(private val client: ApiClient) : WorkoutsApi {

    override suspend fun getWorkouts(): ApiResult<List<CompletedWorkout>> =
        client.getOwn({ userId -> "/workouts" + userListQuery(listOf(userId)) }) { json ->
            json.getJSONArray("workouts").objects().map(::parseWorkout)
        }

    override suspend fun getWorkoutsOf(
        userIds: Collection<Int>,
        until: Instant?,
        limit: Int?
    ): ApiResult<List<LoggedBy<CompletedWorkout>>> = client.send("GET", "/workouts" + userListQuery(userIds, until, limit)) { json ->
        json.getJSONArray("workouts").objects().map { it.toLoggedBy(::parseWorkout) }
    }

    override suspend fun putWorkout(workoutId: Uuid, templateId: Uuid, workout: FinishedWorkout): ApiResult<Unit> {
        val body = JSONObject()
            .put("template_id", templateId.toString())
            .put("started_at", workout.startedAt.toString())
            .put("completed_at", workout.completedAt.toString())
            .put("exercises", JSONArray(workout.exercises.map { exercise ->
                JSONObject()
                    .put("exercise_id", exercise.exerciseId.toString())
                    .put("sets", JSONArray(exercise.sets.map { JSONObject().put("reps", it.reps).put("weight_grams", it.weightGrams) }))
            }))
        return client.send("PUT", "/workouts/$workoutId", body) {}
    }

    override suspend fun deleteWorkout(workoutId: Uuid): ApiResult<Unit> = client.send("DELETE", "/workouts/$workoutId") {}
}

private fun parseWorkout(json: JSONObject) = CompletedWorkout(
    id = Uuid.parse(json.getString("workout_id")),
    templateId = Uuid.parse(json.getString("template_id")),
    name = json.getString("template_name"),
    startedAt = parseTimestamp(json.getString("started_at")),
    completedAt = parseTimestamp(json.getString("completed_at")),
    // Backends up to v0.1.1 list workouts without their exercises.
    exercises = json.optJSONArray("exercises")?.let(::parseExercises).orEmpty()
)
