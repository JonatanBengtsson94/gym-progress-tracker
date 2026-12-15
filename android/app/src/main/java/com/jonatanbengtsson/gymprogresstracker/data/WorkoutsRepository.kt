package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutDao
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutSetEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutWithSets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.net.HttpURLConnection
import kotlin.uuid.Uuid

/** The user's finished workouts, saved on the device and sent to the server by [send]. */
interface WorkoutsRepository {
    /** How many saved workouts haven't been sent to the server yet. */
    val pendingCount: Flow<Int>

    /**
     * Newest first, by when they were completed, including the workouts saved but not yet sent. Each has
     * its template's current name on the device. Holds only workouts saved on the device until the
     * server's have been fetched once.
     */
    val completedWorkouts: Flow<List<CompletedWorkout>>

    /**
     * Saves [workout] on the device as workout [workoutId], replacing one saved before under the same
     * id. It's logged under the user's template with the workout's name, ignoring case, or under a new
     * template created on the device if there is none.
     */
    suspend fun save(workoutId: Uuid, workout: FinishedWorkout)

    /**
     * Sends the saved workouts to the server, oldest first, creating their templates first where needed,
     * and removes each one the server accepts. A workout whose new template has a name the server already
     * has, ignoring case, goes under the server's template. Stops at the first network error, leaving the rest for
     * next time. [SyncResult.ServerError] means the server rejected at least one; the others were sent.
     */
    suspend fun send(): SyncResult

    /** Replaces the stored workouts that have been sent with the server's. They're kept as they are if that fails. */
    suspend fun refresh(): RefreshResult
}

class ApiWorkoutsRepository(
    private val workoutsApi: WorkoutsApi,
    private val templatesApi: TemplatesApi,
    private val pendingWorkoutsRepository: PendingWorkoutsRepository,
    private val templatesRepository: TemplatesRepository,
    private val workoutDao: WorkoutDao
) : WorkoutsRepository {

    override val pendingCount: Flow<Int> = pendingWorkoutsRepository.workouts.map { it.size }

    override val completedWorkouts: Flow<List<CompletedWorkout>> = combine(
        workoutDao.observeWorkouts(),
        pendingWorkoutsRepository.workouts,
        templatesRepository.templates
    ) { stored, pending, templates ->
        val names = templates.associate { it.id to it.name }
        // A workout is both stored and pending just after it's sent, or when it has been saved again since.
        (pending.map { it.workout.toCompletedWorkout(it.workoutId, it.templateId) } + stored.map { it.toCompletedWorkout() })
            .distinctBy { it.id }
            .map { workout -> names[workout.templateId]?.let { workout.copy(name = it) } ?: workout }
            .sortedWith(compareByDescending<CompletedWorkout> { it.completedAt }.thenByDescending { it.id.toString() })
    }

    override suspend fun save(workoutId: Uuid, workout: FinishedWorkout) {
        // Template names are unique per user regardless of case, so the server rejects a new template
        // whose name only differs in case from an existing one.
        val existing = templatesRepository.templates.first().find { it.name.equals(workout.name, ignoreCase = true) }?.id
        // A template matched here may itself have been created on the device by a workout still waiting to sync.
        val templateIsNew = existing == null ||
            pendingWorkoutsRepository.workouts.first().any { it.templateIsNew && it.templateId == existing }
        pendingWorkoutsRepository.add(PendingWorkout(workoutId, existing ?: Uuid.random(), templateIsNew, workout))
    }

    override suspend fun send(): SyncResult {
        var rejected = false
        for (pending in pendingWorkoutsRepository.workouts.first()) {
            val templateId = if (pending.templateIsNew) {
                when (val created = createTemplate(pending.templateId, pending.workout.name)) {
                    is ApiResult.Success -> created.value
                    ApiResult.ServerError, is ApiResult.Rejected -> {
                        rejected = true
                        continue
                    }
                    ApiResult.NetworkError -> return SyncResult.NetworkError
                    ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
                }
            } else {
                pending.templateId
            }
            when (workoutsApi.putWorkout(pending.workoutId, templateId, pending.workout)) {
                is ApiResult.Success -> {
                    // Stored before it's removed, so it never goes missing from completedWorkouts.
                    val sent = pending.workout.toCompletedWorkout(pending.workoutId, templateId)
                    workoutDao.replaceWorkout(sent.toEntity(), sent.toSetEntities())
                    pendingWorkoutsRepository.remove(pending.workoutId)
                }
                ApiResult.ServerError, is ApiResult.Rejected -> rejected = true
                ApiResult.NetworkError -> return SyncResult.NetworkError
                ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    override suspend fun refresh(): RefreshResult = when (val result = workoutsApi.getWorkouts()) {
        is ApiResult.Success -> {
            workoutDao.replaceWorkouts(result.value.map { it.toEntity() }, result.value.flatMap { it.toSetEntities() })
            RefreshResult.Success
        }
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }

    private fun FinishedWorkout.toCompletedWorkout(workoutId: Uuid, templateId: Uuid) =
        CompletedWorkout(workoutId, templateId, name, startedAt, completedAt, exercises)

    /** Sets were stored in workout order, which is grouped by exercise. */
    private fun WorkoutWithSets.toCompletedWorkout() = CompletedWorkout(
        id = workout.workoutId,
        templateId = workout.templateId,
        name = workout.name,
        startedAt = workout.startedAt,
        completedAt = workout.completedAt,
        exercises = sets.sortedBy { it.position }
            .groupBy { it.exerciseId }
            .map { (exerciseId, sets) ->
                WorkoutExercise(exerciseId, sets.first().exerciseName, sets.map { WorkoutSet(it.reps, it.weightGrams) })
            }
    )

    private fun CompletedWorkout.toEntity() = WorkoutEntity(id, templateId, name, startedAt, completedAt)

    private fun CompletedWorkout.toSetEntities(): List<WorkoutSetEntity> =
        exercises
            .flatMap { exercise -> exercise.sets.map { set -> exercise to set } }
            .mapIndexed { position, (exercise, set) ->
                WorkoutSetEntity(id, position, exercise.exerciseId, exercise.name, set.reps, set.weightGrams)
            }

    /**
     * Creates the template [templateId] named [name] and returns its id, or the id of the template the
     * server already has with the name, ignoring case.
     */
    private suspend fun createTemplate(templateId: Uuid, name: String): ApiResult<Uuid> =
        when (val put = templatesApi.putTemplate(templateId, name)) {
            is ApiResult.Success -> ApiResult.Success(templateId)
            is ApiResult.Rejected -> {
                val existing = if (put.status == HttpURLConnection.HTTP_CONFLICT) {
                    (templatesApi.getTemplates() as? ApiResult.Success)?.value?.find { it.name.equals(name, ignoreCase = true) }
                } else {
                    null
                }
                existing?.let { ApiResult.Success(it.id) } ?: put
            }
            ApiResult.ServerError -> ApiResult.ServerError
            ApiResult.NetworkError -> ApiResult.NetworkError
            ApiResult.Unauthorized -> ApiResult.Unauthorized
        }
}
