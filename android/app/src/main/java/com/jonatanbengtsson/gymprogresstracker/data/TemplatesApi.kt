package com.jonatanbengtsson.gymprogresstracker.data

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.Instant
import kotlin.uuid.Uuid

data class WorkoutSet(val reps: Int, val weightGrams: Int) {
    /** The weight in kg without trailing zeros, such as "62.5". */
    val weightKg: String get() = BigDecimal(weightGrams).movePointLeft(3).stripTrailingZeros().toPlainString()
}

data class WorkoutExercise(val exerciseId: Uuid, val name: String, val sets: List<WorkoutSet>)

data class LatestWorkout(
    val workoutId: Uuid,
    val startedAt: Instant,
    val completedAt: Instant,
    val exercises: List<WorkoutExercise>
)

/** The most characters a template name can have, as the backend stores it in a VARCHAR(100). */
const val MAX_TEMPLATE_NAME_LENGTH = 100

/** Whether [name] is short enough to be a template name, counting characters as the backend does. */
fun fitsTemplateName(name: String) = name.codePointCount(0, name.length) <= MAX_TEMPLATE_NAME_LENGTH

/** [latestWorkout] is null when no workout has been logged under the template yet. */
data class WorkoutTemplate(val id: Uuid, val name: String, val latestWorkout: LatestWorkout?)

interface TemplatesApi {
    /** Lists the user's templates, most recently performed first. */
    suspend fun getTemplates(): ApiResult<List<WorkoutTemplate>>

    /**
     * Names the user's template [templateId] [name], creating it if there's none with that id. Another of
     * the user's templates already having the name, ignoring case, is [ApiResult.Rejected] with 409.
     */
    suspend fun putTemplate(templateId: Uuid, name: String): ApiResult<Unit>
}

class HttpTemplatesApi(private val client: ApiClient) : TemplatesApi {

    override suspend fun getTemplates(): ApiResult<List<WorkoutTemplate>> = client.send("GET", "/templates") { json ->
        json.getJSONArray("templates").objects().map { template ->
            WorkoutTemplate(
                id = Uuid.parse(template.getString("template_id")),
                name = template.getString("template_name"),
                latestWorkout = template.optJSONObject("latest_workout")?.let(::parseLatestWorkout)
            )
        }
    }

    override suspend fun putTemplate(templateId: Uuid, name: String): ApiResult<Unit> {
        val body = JSONObject().put("template_name", name)
        return client.send("PUT", "/templates/$templateId", body) {}
    }

    private fun parseLatestWorkout(json: JSONObject) = LatestWorkout(
        workoutId = Uuid.parse(json.getString("workout_id")),
        startedAt = parseTimestamp(json.getString("started_at")),
        completedAt = parseTimestamp(json.getString("completed_at")),
        exercises = parseExercises(json.getJSONArray("exercises"))
    )
}

/** A workout's exercises with their sets, as the backend sends them. */
fun parseExercises(json: JSONArray): List<WorkoutExercise> = json.objects().map { exercise ->
    WorkoutExercise(
        exerciseId = Uuid.parse(exercise.getString("exercise_id")),
        name = exercise.getString("exercise_name"),
        sets = exercise.getJSONArray("sets").objects().map { set ->
            WorkoutSet(reps = set.getInt("reps"), weightGrams = set.getInt("weight_grams"))
        }
    )
}
