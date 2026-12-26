package com.jonatanbengtsson.liftnotes.data

import com.jonatanbengtsson.liftnotes.data.local.CreatedExerciseEntity
import com.jonatanbengtsson.liftnotes.data.local.DeletedExerciseEntity
import com.jonatanbengtsson.liftnotes.data.local.ExerciseDao
import com.jonatanbengtsson.liftnotes.data.local.ExerciseEntity
import com.jonatanbengtsson.liftnotes.data.local.ExerciseRenameEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.uuid.Uuid

/** The exercises the user can pick from, kept on the device so they're there offline too. */
interface ExercisesRepository {
    /**
     * The global and the user's own exercises, with what was created, renamed and deleted on the device,
     * sorted by name, ignoring case. The global ones are the [builtInExercises] until the server's have been
     * fetched.
     */
    val exercises: Flow<List<Exercise>>

    /** The ids of the [exercises] that are the user's own, which can be renamed and deleted. */
    val ownExerciseIds: Flow<Set<Uuid>>

    /** How many exercises were created, renamed or deleted on the device without the server having been told yet. */
    val pendingCount: Flow<Int>

    /**
     * Creates one of the user's own exercises named [name], trimmed, on the device until [sendChanges]
     * sends it. Returns it, or the exercise that already has the name, ignoring case, which is restored if
     * it was deleted and the server hasn't been told yet. Returns null and creates nothing if the name is
     * blank or too long.
     */
    suspend fun create(name: String): Exercise?

    /**
     * Names the user's own exercise [exerciseId] [name], trimmed, on the device until [sendChanges] sends
     * it, also in the workouts logged with it. Does nothing if it isn't the user's own, or if the name is
     * blank, too long, or another exercise has it, ignoring case.
     */
    suspend fun rename(exerciseId: Uuid, name: String)

    /**
     * Deletes the user's own exercise [exerciseId] on the device until [sendChanges] sends it. Workouts
     * logged with it keep it, and so can one that isn't saved yet if [isInUnsavedWorkout]. Does nothing if
     * it isn't the user's own.
     */
    suspend fun delete(exerciseId: Uuid, isInUnsavedWorkout: Boolean = false)

    /**
     * Sends the exercises created, renamed and deleted on the device. Where the server already has one
     * with a created one's name, the server's takes its place, also in the workout in progress and the
     * saved workouts. So does the server's with the name of one of the [builtInExercises], which is created
     * as the user's own if there is none. Stops at the first network error, leaving the rest for next time.
     * A rename or deletion the server refuses is dropped, and any other change it refuses or fails is kept;
     * either is reported as [SyncResult.ServerError].
     */
    suspend fun sendChanges(): SyncResult

    /** Replaces the stored global exercises and the user's own with the server's. They're kept as they are if that fails. */
    suspend fun refresh(): RefreshResult
}

class RoomExercisesRepository(
    private val api: ExercisesApi,
    private val dao: ExerciseDao,
    private val activeWorkoutRepository: ActiveWorkoutRepository,
    private val pendingWorkoutsRepository: PendingWorkoutsRepository
) : ExercisesRepository {

    private data class DeviceExercise(val exercise: Exercise, val isOwn: Boolean, val isDeleted: Boolean)

    /** Every exercise on the device, including those deleted that the server hasn't been told about. */
    private val deviceExercises: Flow<List<DeviceExercise>> = combine(
        dao.observeExercises(),
        dao.observeCreatedExercises(),
        dao.observeRenames(),
        dao.observeDeletedExercises()
    ) { stored, created, renames, deleted ->
        val names = renames.associate { it.exerciseId to it.name }
        val deletedIds = deleted.map { it.exerciseId }.toSet()
        val builtIn = if (stored.none { it.isGlobal }) builtInExercises.map { ExerciseEntity(it.id, it.name, isGlobal = true) } else emptyList()
        // The stored and the created are read separately, so an exercise can be in both just after it's sent.
        (builtIn + stored.map { ExerciseEntity(it.exerciseId, names[it.exerciseId] ?: it.name, it.isGlobal) } +
            created.map { ExerciseEntity(it.exerciseId, it.name, isGlobal = false) })
            .distinctBy { it.exerciseId }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.exerciseId.toString() }))
            .map { DeviceExercise(Exercise(it.exerciseId, it.name), isOwn = !it.isGlobal, isDeleted = it.exerciseId in deletedIds) }
    }

    override val exercises: Flow<List<Exercise>> =
        deviceExercises.map { all -> all.filter { !it.isDeleted }.map { it.exercise } }

    override val ownExerciseIds: Flow<Set<Uuid>> =
        deviceExercises.map { all -> all.filter { it.isOwn && !it.isDeleted }.map { it.exercise.id }.toSet() }

    override val pendingCount: Flow<Int> =
        combine(dao.observeCreatedExercises(), dao.observeRenames(), dao.observeDeletedExercises()) { created, renames, deleted ->
            created.size + renames.size + deleted.size
        }

    override suspend fun create(name: String): Exercise? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || !fitsExerciseName(trimmed)) return null
        val existing = deviceExercises.first()
            .filter { it.exercise.name.equals(trimmed, ignoreCase = true) }
            .minByOrNull { it.isDeleted }
        if (existing != null) {
            if (existing.isDeleted) dao.unmarkDeleted(existing.exercise.id)
            return existing.exercise
        }
        val exercise = Exercise(Uuid.random(), trimmed)
        dao.insertCreatedExercise(CreatedExerciseEntity(exercise.id, exercise.name))
        return exercise
    }

    override suspend fun rename(exerciseId: Uuid, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || !fitsExerciseName(trimmed)) return
        if (exerciseId !in ownExerciseIds.first()) return
        if (exercises.first().any { it.id != exerciseId && it.name.equals(trimmed, ignoreCase = true) }) return

        if (dao.observeCreatedExercises().first().any { it.exerciseId == exerciseId }) {
            dao.renameCreatedExercise(exerciseId, trimmed)
        } else {
            dao.upsertRename(ExerciseRenameEntity(exerciseId, trimmed))
        }
        dao.renameInStoredSets(exerciseId, trimmed)
        replaceInWorkouts(exerciseId, Exercise(exerciseId, trimmed))
    }

    override suspend fun delete(exerciseId: Uuid, isInUnsavedWorkout: Boolean) {
        if (exerciseId !in ownExerciseIds.first()) return
        val onlyOnDevice = dao.observeCreatedExercises().first().any { it.exerciseId == exerciseId }
        // The server has to have an exercise for the workouts logged with it, even a deleted one.
        if (onlyOnDevice && !isInUnsavedWorkout && exerciseId !in exerciseIdsInWorkouts()) {
            dao.deleteCreatedExercise(exerciseId)
        } else {
            dao.markDeleted(DeletedExerciseEntity(exerciseId))
        }
    }

    override suspend fun sendChanges(): SyncResult {
        var rejected = false
        // Replacing the built-in exercises can create some. Deletions and renames can free a name that a later
        // change takes. Exercises that were created and deleted on the device can only be deleted once they've
        // been created, so deletions are sent again.
        for (send in listOf(::replaceBuiltIn, ::sendDeletions, ::sendRenames, ::sendCreated, ::sendDeletions)) {
            when (val sent = send()) {
                SyncResult.Success -> {}
                SyncResult.ServerError -> rejected = true
                SyncResult.NetworkError, SyncResult.NotLoggedIn -> return sent
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    /**
     * Puts the exercises with the same names in place of the [builtInExercises] in the workout in progress and
     * the saved workouts, creating those the server doesn't have.
     */
    private suspend fun replaceBuiltIn(): SyncResult {
        if (dao.observeExercises().first().none { it.isGlobal }) {
            when (refresh()) {
                RefreshResult.Success -> {}
                RefreshResult.NotLoggedIn -> return SyncResult.NotLoggedIn
                RefreshResult.NetworkError -> return SyncResult.NetworkError
                RefreshResult.ServerError -> return SyncResult.ServerError
            }
        }
        val usedIds = exerciseIdsInWorkouts()
        for (builtIn in builtInExercises.filter { it.id in usedIds }) {
            create(builtIn.name)?.let { replaceInWorkouts(builtIn.id, it) }
        }
        return SyncResult.Success
    }

    /** Skips the exercises the server doesn't have yet. */
    private suspend fun sendDeletions(): SyncResult {
        var rejected = false
        val notSent = dao.observeCreatedExercises().first().map { it.exerciseId }.toSet()
        for ((exerciseId) in dao.observeDeletedExercises().first().filter { it.exerciseId !in notSent }) {
            when (api.deleteExercise(exerciseId)) {
                is ApiResult.Success -> dao.applyDeletion(exerciseId)
                is ApiResult.Rejected -> {
                    dao.unmarkDeleted(exerciseId)
                    rejected = true
                }
                ApiResult.ServerError -> rejected = true
                ApiResult.NetworkError -> return SyncResult.NetworkError
                ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    private suspend fun sendRenames(): SyncResult {
        var rejected = false
        for (rename in dao.observeRenames().first()) {
            when (api.renameExercise(rename.exerciseId, rename.name)) {
                is ApiResult.Success -> dao.applyRename(rename)
                is ApiResult.Rejected -> {
                    dao.deleteRename(rename.exerciseId, rename.name)
                    rejected = true
                }
                ApiResult.ServerError -> rejected = true
                ApiResult.NetworkError -> return SyncResult.NetworkError
                ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    private suspend fun sendCreated(): SyncResult {
        var rejected = false
        for (created in dao.observeCreatedExercises().first()) {
            when (val result = api.createExercise(Exercise(created.exerciseId, created.name))) {
                is ApiResult.Success -> {
                    val (stored, isGlobal) = result.value
                    if (stored.id != created.exerciseId) replaceInWorkouts(created.exerciseId, stored)
                    // Removed last, so an interrupted replacement is done again by the next sync.
                    dao.replaceCreatedExercise(created.exerciseId, ExerciseEntity(stored.id, stored.name, isGlobal))
                }
                ApiResult.ServerError, is ApiResult.Rejected -> rejected = true
                ApiResult.NetworkError -> return SyncResult.NetworkError
                ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    /** The ids of the exercises in the workout in progress and the saved workouts. */
    private suspend fun exerciseIdsInWorkouts(): Set<Uuid> =
        activeWorkoutRepository.workout.filterNotNull().first().exercises.map { it.exercise.id }.toSet() +
            pendingWorkoutsRepository.workouts.first().flatMap { pending -> pending.workout.exercises.map { it.exerciseId } }

    /** Puts [replacement] in place of the exercise in the workout in progress and the saved workouts. */
    private suspend fun replaceInWorkouts(exerciseId: Uuid, replacement: Exercise) {
        // Updates are ignored until the workout has loaded.
        activeWorkoutRepository.workout.filterNotNull().first()
        activeWorkoutRepository.update { it.replaceExercise(exerciseId, replacement) }
        pendingWorkoutsRepository.replaceExercise(exerciseId, replacement)
    }

    override suspend fun refresh(): RefreshResult = when (val result = api.getExercises()) {
        is ApiResult.Success -> {
            dao.replaceExercises(result.value.map { (exercise, isGlobal) -> ExerciseEntity(exercise.id, exercise.name, isGlobal) })
            RefreshResult.Success
        }
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }
}
