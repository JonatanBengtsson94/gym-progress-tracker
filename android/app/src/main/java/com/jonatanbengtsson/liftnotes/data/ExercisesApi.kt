package com.jonatanbengtsson.liftnotes.data

import org.json.JSONObject
import kotlin.uuid.Uuid

data class Exercise(val id: Uuid, val name: String)

/** An [exercise] the server has: one every user has if it [isGlobal], and otherwise one of the user's own. */
data class ServerExercise(val exercise: Exercise, val isGlobal: Boolean)

/** The most characters an exercise name can have, as the backend stores it in a VARCHAR(100). */
const val MAX_EXERCISE_NAME_LENGTH = 100

/** Whether [name] is short enough to be an exercise name, counting characters as the backend does. */
fun fitsExerciseName(name: String) = name.codePointCount(0, name.length) <= MAX_EXERCISE_NAME_LENGTH

interface ExercisesApi {
    /** Lists the global exercises and the user's own, sorted by name. */
    suspend fun getExercises(): ApiResult<List<ServerExercise>>

    /**
     * Creates [exercise] as one of the user's own and returns it. If the user already has an exercise
     * with its id, or there's one of their own or a global one with its name, ignoring case, nothing is
     * created and that exercise is returned instead.
     */
    suspend fun createExercise(exercise: Exercise): ApiResult<ServerExercise>

    /**
     * Names the user's own exercise [exerciseId] [name]. Another of the user's own or a global one already
     * having the name, ignoring case, is [ApiResult.Rejected] with 409.
     */
    suspend fun renameExercise(exerciseId: Uuid, name: String): ApiResult<Unit>

    /** Deletes the user's own exercise [exerciseId], if there is one. Workouts logged with it keep it. */
    suspend fun deleteExercise(exerciseId: Uuid): ApiResult<Unit>
}

class HttpExercisesApi(private val client: ApiClient) : ExercisesApi {

    override suspend fun getExercises(): ApiResult<List<ServerExercise>> = client.send("GET", "/exercises") { json ->
        json.getJSONArray("exercises").objects().map(::parseExercise)
    }

    override suspend fun createExercise(exercise: Exercise): ApiResult<ServerExercise> {
        val body = JSONObject().put("exercise_id", exercise.id.toString()).put("exercise_name", exercise.name)
        return client.send("POST", "/exercises", body, ::parseExercise)
    }

    override suspend fun renameExercise(exerciseId: Uuid, name: String): ApiResult<Unit> =
        client.send("PUT", "/exercises/$exerciseId", JSONObject().put("exercise_name", name)) {}

    override suspend fun deleteExercise(exerciseId: Uuid): ApiResult<Unit> = client.send("DELETE", "/exercises/$exerciseId") {}

    private fun parseExercise(json: JSONObject) = ServerExercise(
        Exercise(id = Uuid.parse(json.getString("exercise_id")), name = json.getString("exercise_name")),
        isGlobal = json.get("user_id") == JSONObject.NULL
    )
}
