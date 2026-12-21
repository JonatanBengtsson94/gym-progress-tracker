package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.TemplateDao
import com.jonatanbengtsson.gymprogresstracker.data.local.TemplateEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.TemplateLatestWorkout
import com.jonatanbengtsson.gymprogresstracker.data.local.TemplateRenameEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.TemplateSetEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.TemplateWithSets
import com.jonatanbengtsson.gymprogresstracker.data.local.WorkoutDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.uuid.Uuid

/** The user's templates, each with its latest workout, kept on the device so they're there offline too. */
interface TemplatesRepository {
    /**
     * Most recently performed first, including the workouts saved, edited and deleted but not yet synced
     * and the templates they create, under the names they were renamed to on the device. Holds only those until the
     * templates have been fetched once.
     */
    val templates: Flow<List<WorkoutTemplate>>

    /** How many templates were renamed on the device without the server having been told yet. */
    val pendingCount: Flow<Int>

    /**
     * Names the template [templateId] [name], trimmed, on the device until [sendRenames] sends it. Does
     * nothing if the name is blank, too long, or another template has it, ignoring case.
     */
    suspend fun rename(templateId: Uuid, name: String)

    /**
     * Sends the renames made on the device, creating each template that's only on the device so far.
     * Stops at the first network error, leaving the rest for next time. A rename the server refuses is
     * dropped, and one it fails is kept; either is reported as [SyncResult.ServerError].
     */
    suspend fun sendRenames(): SyncResult

    /** Replaces the stored templates with the server's. They're kept as they are if that fails. */
    suspend fun refresh(): RefreshResult
}

class RoomTemplatesRepository(
    private val api: TemplatesApi,
    private val dao: TemplateDao,
    private val workoutDao: WorkoutDao,
    private val pendingWorkoutsRepository: PendingWorkoutsRepository
) : TemplatesRepository {

    private val storedWorkouts: Flow<List<CompletedWorkout>> =
        workoutDao.observeWorkouts().map { workouts -> workouts.map { it.toCompletedWorkout() } }

    private val deletedWorkoutIds: Flow<Set<Uuid>> =
        workoutDao.observeDeletedWorkouts().map { deleted -> deleted.map { it.workoutId }.toSet() }

    override val templates: Flow<List<WorkoutTemplate>> =
        combine(
            dao.observeTemplates(),
            pendingWorkoutsRepository.workouts,
            dao.observeRenames(),
            storedWorkouts,
            deletedWorkoutIds
        ) { templates, pending, renames, stored, deletedIds ->
            val names = renames.associate { it.templateId to it.name }
            val changedIds = deletedIds + pending.map { it.workoutId }
            withPendingWorkouts(templates.map { it.toTemplate().withoutWorkouts(changedIds, stored) }, pending)
                .map { template -> names[template.id]?.let { template.copy(name = it) } ?: template }
        }

    override val pendingCount: Flow<Int> = dao.observeRenames().map { it.size }

    override suspend fun rename(templateId: Uuid, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || !fitsTemplateName(trimmed)) return
        if (templates.first().any { it.id != templateId && it.name.equals(trimmed, ignoreCase = true) }) return
        dao.upsertRename(TemplateRenameEntity(templateId, trimmed))
        pendingWorkoutsRepository.renameTemplate(templateId, trimmed)
    }

    override suspend fun sendRenames(): SyncResult {
        var rejected = false
        for (rename in dao.observeRenames().first()) {
            when (api.putTemplate(rename.templateId, rename.name)) {
                is ApiResult.Success -> dao.applyRename(rename)
                is ApiResult.Rejected -> {
                    dao.deleteRename(rename.templateId, rename.name)
                    rejected = true
                }
                ApiResult.ServerError -> rejected = true
                ApiResult.NetworkError -> return SyncResult.NetworkError
                ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    override suspend fun refresh(): RefreshResult = when (val result = api.getTemplates()) {
        is ApiResult.Success -> {
            dao.replaceTemplates(
                templates = result.value.mapIndexed { position, template -> template.toEntity(position) },
                sets = result.value.flatMap { it.toSetEntities() }
            )
            RefreshResult.Success
        }
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }

    /** If the latest workout is one of [workoutIds], the newest of the [stored] ones that isn't takes its place. */
    private fun WorkoutTemplate.withoutWorkouts(workoutIds: Set<Uuid>, stored: List<CompletedWorkout>): WorkoutTemplate {
        if (latestWorkout?.workoutId !in workoutIds) return this
        val latest = stored.filter { it.templateId == id && it.id !in workoutIds }.maxByOrNull { it.completedAt }
        return copy(latestWorkout = latest?.let { LatestWorkout(it.id, it.startedAt, it.completedAt, it.exercises) })
    }

    /**
     * [templates] with each of the [pending] workouts as its template's latest workout when it's newer,
     * adding the templates they create, re-sorted most recently performed first. A template is matched
     * by id, or by name ignoring case, since the server returns its own template for a name it already
     * has when the one created on the device is synced.
     */
    private fun withPendingWorkouts(templates: List<WorkoutTemplate>, pending: List<PendingWorkout>): List<WorkoutTemplate> {
        val merged = templates.toMutableList()
        for ((workoutId, templateId, _, workout) in pending) {
            val latest = LatestWorkout(workoutId, workout.startedAt, workout.completedAt, workout.exercises)
            val index = merged.indexOfFirst { it.id == templateId }
                .takeIf { it >= 0 } ?: merged.indexOfFirst { it.name.equals(workout.name, ignoreCase = true) }
            if (index < 0) {
                merged += WorkoutTemplate(templateId, workout.name, latest)
            } else {
                val current = merged[index].latestWorkout
                if (current == null || current.completedAt < workout.completedAt) {
                    merged[index] = merged[index].copy(latestWorkout = latest)
                }
            }
        }
        // Stable, so templates never performed keep the server's order.
        return merged.sortedWith(compareByDescending(nullsFirst()) { it.latestWorkout?.completedAt })
    }

    private fun WorkoutTemplate.toEntity(position: Int) = TemplateEntity(
        templateId = id,
        name = name,
        position = position,
        latestWorkout = latestWorkout?.let { TemplateLatestWorkout(it.workoutId, it.startedAt, it.completedAt) }
    )

    /** The latest workout's sets in the order they were logged, which is grouped by exercise. */
    private fun WorkoutTemplate.toSetEntities(): List<TemplateSetEntity> =
        latestWorkout?.exercises.orEmpty()
            .flatMap { exercise -> exercise.sets.map { set -> exercise to set } }
            .mapIndexed { position, (exercise, set) ->
                TemplateSetEntity(id, position, exercise.exerciseId, exercise.name, set.reps, set.weightGrams)
            }

    private fun TemplateWithSets.toTemplate() = WorkoutTemplate(
        id = template.templateId,
        name = template.name,
        latestWorkout = template.latestWorkout?.let { latest ->
            LatestWorkout(
                workoutId = latest.workoutId,
                startedAt = latest.startedAt,
                completedAt = latest.completedAt,
                exercises = sets.sortedBy { it.position }
                    .groupBy { it.exerciseId }
                    .map { (exerciseId, sets) ->
                        WorkoutExercise(exerciseId, sets.first().exerciseName, sets.map { WorkoutSet(it.reps, it.weightGrams) })
                    }
            )
        }
    )
}
