package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.CreatedExerciseEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.DeletedExerciseEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.ExerciseDao
import com.jonatanbengtsson.gymprogresstracker.data.local.ExerciseEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.ExerciseRenameEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class RoomExercisesRepositoryTest {

    private class FakeExerciseDao : ExerciseDao {
        val exercises = MutableStateFlow(emptyList<ExerciseEntity>())
        val created = MutableStateFlow(emptyList<CreatedExerciseEntity>())

        override fun observeExercises() = exercises

        override suspend fun replaceExercises(isGlobal: Boolean, exercises: List<ExerciseEntity>) {
            this.exercises.value = this.exercises.value.filter { it.isGlobal != isGlobal } + exercises
        }

        override fun observeCreatedExercises() = created

        override suspend fun insertCreatedExercise(exercise: CreatedExerciseEntity) {
            created.value += exercise
        }

        override suspend fun insertExerciseIfMissing(exercise: ExerciseEntity) {
            if (exercises.value.none { it.exerciseId == exercise.exerciseId }) exercises.value += exercise
        }

        override suspend fun deleteCreatedExercise(exerciseId: Uuid) {
            created.value = created.value.filter { it.exerciseId != exerciseId }
        }

        override suspend fun renameCreatedExercise(exerciseId: Uuid, name: String) {
            created.value = created.value.map { if (it.exerciseId == exerciseId) it.copy(name = name) else it }
        }

        val renames = MutableStateFlow(emptyList<ExerciseRenameEntity>())
        val deleted = MutableStateFlow(emptyList<DeletedExerciseEntity>())
        val renamedInStoredSets = mutableListOf<Pair<Uuid, String>>()

        override fun observeRenames() = renames

        override suspend fun upsertRename(rename: ExerciseRenameEntity) {
            renames.value = renames.value.filter { it.exerciseId != rename.exerciseId } + rename
        }

        override suspend fun updateName(exerciseId: Uuid, name: String) {
            exercises.value = exercises.value.map { if (it.exerciseId == exerciseId) it.copy(name = name) else it }
        }

        override suspend fun deleteRename(exerciseId: Uuid, name: String) {
            renames.value -= ExerciseRenameEntity(exerciseId, name)
        }

        override suspend fun deleteRenames(exerciseId: Uuid) {
            renames.value = renames.value.filter { it.exerciseId != exerciseId }
        }

        override suspend fun renameInStoredSets(exerciseId: Uuid, name: String) {
            renamedInStoredSets += exerciseId to name
        }

        override suspend fun renameInWorkoutSets(exerciseId: Uuid, name: String) = error("Renamed by renameInStoredSets")
        override suspend fun renameInTemplateSets(exerciseId: Uuid, name: String) = error("Renamed by renameInStoredSets")

        override fun observeDeletedExercises() = deleted

        override suspend fun markDeleted(exercise: DeletedExerciseEntity) {
            if (exercise !in deleted.value) deleted.value += exercise
        }

        override suspend fun unmarkDeleted(exerciseId: Uuid) {
            deleted.value -= DeletedExerciseEntity(exerciseId)
        }

        override suspend fun deleteExercise(exerciseId: Uuid) {
            exercises.value = exercises.value.filter { it.exerciseId != exerciseId }
        }

        override suspend fun deleteExercises(isGlobal: Boolean) = error("Replaced as a whole by replaceExercises")
        override suspend fun insertExercises(exercises: List<ExerciseEntity>) = error("Replaced as a whole by replaceExercises")
    }

    private class FakeExercisesApi(
        var globalResult: ApiResult<List<Exercise>>,
        var ownResult: ApiResult<List<Exercise>>
    ) : ExercisesApi {
        var globalCalls = 0
        var ownCalls = 0
        val sent = mutableListOf<Exercise>()

        /** Answers a create, by default storing the exercise as it was sent. */
        var onCreate: (Exercise) -> ApiResult<Exercise> = { ApiResult.Success(it) }

        /** The renames and deletions received, in order. */
        val changes = mutableListOf<String>()
        var changeResult: ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun renameExercise(exerciseId: Uuid, name: String): ApiResult<Unit> {
            changes += "rename $exerciseId $name"
            return changeResult
        }

        override suspend fun deleteExercise(exerciseId: Uuid): ApiResult<Unit> {
            changes += "delete $exerciseId"
            return changeResult
        }

        override suspend fun createExercise(exercise: Exercise): ApiResult<Exercise> {
            sent += exercise
            changes += "create ${exercise.id}"
            return onCreate(exercise)
        }

        override suspend fun getGlobalExercises(): ApiResult<List<Exercise>> {
            globalCalls++
            return globalResult
        }

        override suspend fun getExercises(): ApiResult<List<Exercise>> {
            ownCalls++
            return ownResult
        }
    }

    private val benchPress = Exercise(testId(1), "Bench Press (Barbell)")
    private val squat = Exercise(testId(2), "Squat (Barbell)")
    private val landminePress = Exercise(testId(3), "Landmine Press")

    private val dao = FakeExerciseDao()
    private val api = FakeExercisesApi(ApiResult.Success(listOf(benchPress, squat)), ApiResult.Success(listOf(landminePress)))
    private val activeWorkoutRepository = FakeActiveWorkoutRepository()
    private val pendingWorkoutsRepository = FakePendingWorkoutsRepository()
    private val repository = RoomExercisesRepository(api, dao, activeWorkoutRepository, pendingWorkoutsRepository)

    @Test
    fun `nothing is stored until the first fetch`() = runTest {
        assertEquals(emptyList<Exercise>(), repository.exercises.first())
    }

    @Test
    fun `a refresh stores the global and the user's own exercises`() = runTest {
        assertEquals(RefreshResult.Success, repository.refresh())

        assertEquals(
            listOf(
                ExerciseEntity(benchPress.id, benchPress.name, isGlobal = true),
                ExerciseEntity(squat.id, squat.name, isGlobal = true),
                ExerciseEntity(landminePress.id, landminePress.name, isGlobal = false)
            ),
            dao.exercises.value
        )
    }

    @Test
    fun `both kinds are listed together, sorted by name ignoring case`() = runTest {
        api.ownResult = ApiResult.Success(listOf(landminePress, Exercise(testId(4), "bench press (barbell)")))

        repository.refresh()

        assertEquals(
            listOf("Bench Press (Barbell)", "bench press (barbell)", "Landmine Press", "Squat (Barbell)"),
            repository.exercises.first().map { it.name }
        )
    }

    @Test
    fun `a refresh replaces what was stored`() = runTest {
        repository.refresh()
        api.globalResult = ApiResult.Success(listOf(squat))
        api.ownResult = ApiResult.Success(emptyList())

        repository.refresh()

        assertEquals(listOf(squat), repository.exercises.first())
    }

    @Test
    fun `without a session the global exercises are still refreshed`() = runTest {
        api.ownResult = ApiResult.Unauthorized

        assertEquals(RefreshResult.NotLoggedIn, repository.refresh())

        assertEquals(listOf(benchPress, squat), repository.exercises.first())
    }

    @Test
    fun `a failed global refresh keeps everything stored and fetches nothing more`() = runTest {
        repository.refresh()

        for ((result, expected) in listOf(
            ApiResult.NetworkError to RefreshResult.NetworkError,
            ApiResult.ServerError to RefreshResult.ServerError
        )) {
            api.globalResult = result

            assertEquals(expected, repository.refresh())
            assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
        }
        assertEquals(1, api.ownCalls)
    }

    @Test
    fun `a failed refresh of the user's own exercises keeps them`() = runTest {
        repository.refresh()
        api.ownResult = ApiResult.NetworkError

        assertEquals(RefreshResult.NetworkError, repository.refresh())

        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
    }

    @Test
    fun `a fresh install fetches only the global exercises`() = runTest {
        repository.fetchGlobalIfNoneStored()

        assertEquals(1, api.globalCalls)
        assertEquals(0, api.ownCalls)
        assertEquals(listOf(benchPress, squat), repository.exercises.first())
    }

    @Test
    fun `the global exercises aren't fetched again once stored`() = runTest {
        repository.fetchGlobalIfNoneStored()

        repository.fetchGlobalIfNoneStored()

        assertEquals(1, api.globalCalls)
    }

    @Test
    fun `the user's own exercises alone don't stop the global ones being fetched`() = runTest {
        dao.exercises.value = listOf(ExerciseEntity(landminePress.id, landminePress.name, isGlobal = false))

        repository.fetchGlobalIfNoneStored()

        assertEquals(1, api.globalCalls)
    }

    @Test
    fun `a failed fetch of the global exercises is tried again next time`() = runTest {
        api.globalResult = ApiResult.NetworkError
        repository.fetchGlobalIfNoneStored()
        api.globalResult = ApiResult.Success(listOf(benchPress))

        repository.fetchGlobalIfNoneStored()

        assertEquals(2, api.globalCalls)
        assertEquals(listOf(benchPress), repository.exercises.first())
    }

    @Test
    fun `a created exercise is listed with the others and kept by a refresh`() = runTest {
        repository.refresh()

        val created = repository.create("  Zercher Squat ")

        assertEquals("Zercher Squat", created?.name)
        repository.refresh()
        assertEquals(listOf(benchPress, landminePress, squat, created), repository.exercises.first())
    }

    @Test
    fun `creating an exercise with a name that's taken returns the one that has it`() = runTest {
        repository.refresh()
        val created = repository.create("Zercher Squat")

        assertEquals(squat, repository.create("squat (barbell)"))
        assertEquals(created, repository.create("zercher squat"))
        assertEquals(1, dao.created.value.size)
    }

    @Test
    fun `a blank or too long name creates nothing`() = runTest {
        assertNull(repository.create("  "))
        assertNull(repository.create("a".repeat(101)))
        assertEquals(emptyList<CreatedExerciseEntity>(), dao.created.value)

        assertEquals("a".repeat(100), repository.create("a".repeat(100))?.name)
    }

    @Test
    fun `sending stores the created exercises as the user's own, once`() = runTest {
        val created = checkNotNull(repository.create("Zercher Squat"))

        assertEquals(SyncResult.Success, repository.sendChanges())
        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(created), api.sent)
        assertEquals(emptyList<CreatedExerciseEntity>(), dao.created.value)
        assertEquals(listOf(ExerciseEntity(created.id, "Zercher Squat", isGlobal = false)), dao.exercises.value)
    }

    @Test
    fun `an exercise the server already has takes the created one's place in the workouts`() = runTest {
        val created = checkNotNull(repository.create("landmine press"))
        val sets = listOf(WorkoutSet(5, 40000))
        activeWorkoutRepository.workout.value = ActiveWorkout(exercises = listOf(WorkoutExerciseEntry(created)))
        pendingWorkoutsRepository.add(
            PendingWorkout(
                testId(20),
                testId(10),
                templateIsNew = false,
                FinishedWorkout("Push day", Instant.EPOCH, Instant.EPOCH, listOf(WorkoutExercise(created.id, created.name, sets)))
            )
        )
        api.onCreate = { ApiResult.Success(landminePress) }

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(WorkoutExerciseEntry(landminePress)), activeWorkoutRepository.workout.value?.exercises)
        assertEquals(
            listOf(WorkoutExercise(landminePress.id, landminePress.name, sets)),
            pendingWorkoutsRepository.workouts.value.single().workout.exercises
        )
        assertEquals(listOf(landminePress), repository.exercises.first())
    }

    @Test
    fun `a refused or failed exercise is kept and the rest are sent`() = runTest {
        for (failure in listOf(ApiResult.ServerError, ApiResult.Rejected(409))) {
            dao.created.value = listOf(CreatedExerciseEntity(testId(5), "Refused"), CreatedExerciseEntity(testId(6), "Accepted"))
            api.onCreate = { if (it.name == "Refused") failure else ApiResult.Success(it) }

            assertEquals(SyncResult.ServerError, repository.sendChanges())

            assertEquals(listOf(CreatedExerciseEntity(testId(5), "Refused")), dao.created.value)
        }
    }

    @Test
    fun `a network error or missing session stops sending and keeps the exercises`() = runTest {
        val created = listOf(CreatedExerciseEntity(testId(5), "First"), CreatedExerciseEntity(testId(6), "Second"))
        dao.created.value = created

        for ((result, expected) in listOf(
            ApiResult.NetworkError to SyncResult.NetworkError,
            ApiResult.Unauthorized to SyncResult.NotLoggedIn
        )) {
            api.sent.clear()
            api.onCreate = { result }

            assertEquals(expected, repository.sendChanges())

            assertEquals(1, api.sent.size)
            assertEquals(created, dao.created.value)
        }
    }

    private fun savedWorkout(exercise: Exercise) = PendingWorkout(
        testId(20),
        testId(10),
        templateIsNew = false,
        FinishedWorkout(
            "Push day",
            Instant.EPOCH,
            Instant.EPOCH,
            listOf(WorkoutExercise(exercise.id, exercise.name, listOf(WorkoutSet(5, 40000))))
        )
    )

    @Test
    fun `only the user's own exercises are listed as theirs`() = runTest {
        repository.refresh()
        val created = checkNotNull(repository.create("Zercher Squat"))

        assertEquals(setOf(landminePress.id, created.id), repository.ownExerciseIds.first())
    }

    @Test
    fun `a renamed exercise has its new name at once, also in the workouts, and is sent`() = runTest {
        repository.refresh()
        val renamed = landminePress.copy(name = "Landmine Row")
        activeWorkoutRepository.workout.value = ActiveWorkout(exercises = listOf(WorkoutExerciseEntry(landminePress)))
        pendingWorkoutsRepository.add(savedWorkout(landminePress))

        repository.rename(landminePress.id, " Landmine Row ")

        assertEquals(listOf(benchPress, renamed, squat), repository.exercises.first())
        assertEquals(listOf(WorkoutExerciseEntry(renamed)), activeWorkoutRepository.workout.value?.exercises)
        assertEquals(listOf(savedWorkout(renamed)), pendingWorkoutsRepository.workouts.value)
        assertEquals(listOf(renamed.id to renamed.name), dao.renamedInStoredSets)

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf("rename ${landminePress.id} Landmine Row"), api.changes)
        assertEquals(emptyList<ExerciseRenameEntity>(), dao.renames.value)
        assertEquals(listOf(benchPress, renamed, squat), repository.exercises.first())
    }

    @Test
    fun `an exercise renamed before it's sent is created under its new name`() = runTest {
        val created = checkNotNull(repository.create("Zerchr Squat"))

        repository.rename(created.id, "Zercher Squat")
        repository.sendChanges()

        assertEquals(listOf(created.copy(name = "Zercher Squat")), api.sent)
        assertEquals(listOf("create ${created.id}"), api.changes)
    }

    @Test
    fun `renames to a blank, too long or taken name, or of a global exercise, are ignored`() = runTest {
        repository.refresh()

        repository.rename(landminePress.id, " ")
        repository.rename(landminePress.id, "a".repeat(101))
        repository.rename(landminePress.id, "squat (barbell)")
        repository.rename(squat.id, "My Squat")

        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
        assertEquals(emptyList<ExerciseRenameEntity>(), dao.renames.value)
    }

    @Test
    fun `an exercise's name can be changed in case only`() = runTest {
        repository.refresh()

        repository.rename(landminePress.id, "landmine press")

        assertEquals(listOf("Bench Press (Barbell)", "landmine press", "Squat (Barbell)"), repository.exercises.first().map { it.name })
    }

    @Test
    fun `created, renamed and deleted exercises count as pending until they're sent`() = runTest {
        repository.refresh()
        assertEquals(0, repository.pendingCount.first())

        val created = repository.create("Cable Fly")!!
        repository.rename(landminePress.id, "Landmine Row")
        repository.delete(created.id)
        repository.create("Hip Thrust")

        assertEquals(2, repository.pendingCount.first())

        repository.delete(landminePress.id)

        assertEquals(3, repository.pendingCount.first())

        repository.sendChanges()

        assertEquals(0, repository.pendingCount.first())
    }

    @Test
    fun `a deleted exercise is gone at once and stays gone, and is sent`() = runTest {
        repository.refresh()

        repository.delete(landminePress.id)
        repository.refresh()

        assertEquals(listOf(benchPress, squat), repository.exercises.first())
        assertEquals(emptySet<Uuid>(), repository.ownExerciseIds.first())

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf("delete ${landminePress.id}"), api.changes)
        assertEquals(emptyList<DeletedExerciseEntity>(), dao.deleted.value)
        assertEquals(listOf(benchPress, squat), repository.exercises.first())
    }

    @Test
    fun `a global exercise can't be deleted`() = runTest {
        repository.refresh()

        repository.delete(squat.id)

        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
    }

    @Test
    fun `an unused exercise deleted before it's sent is never sent`() = runTest {
        val created = checkNotNull(repository.create("Zercher Squat"))

        repository.delete(created.id)
        repository.sendChanges()

        assertEquals(emptyList<String>(), api.changes)
        assertEquals(emptyList<Exercise>(), repository.exercises.first())
    }

    @Test
    fun `an exercise a workout that isn't saved yet needs is created before it's deleted`() = runTest {
        val created = checkNotNull(repository.create("Zercher Squat"))

        repository.delete(created.id, isInUnsavedWorkout = true)

        assertEquals(emptyList<Exercise>(), repository.exercises.first())
        assertEquals(SyncResult.Success, repository.sendChanges())
        assertEquals(listOf("create ${created.id}", "delete ${created.id}"), api.changes)
    }

    @Test
    fun `an exercise a saved workout needs is created before it's deleted`() = runTest {
        val created = checkNotNull(repository.create("Zercher Squat"))
        pendingWorkoutsRepository.add(savedWorkout(created))

        repository.delete(created.id)

        assertEquals(emptyList<Exercise>(), repository.exercises.first())
        assertEquals(SyncResult.Success, repository.sendChanges())
        assertEquals(listOf("create ${created.id}", "delete ${created.id}"), api.changes)
        assertEquals(emptyList<Exercise>(), repository.exercises.first())
        assertEquals(emptyList<DeletedExerciseEntity>(), dao.deleted.value)
    }

    @Test
    fun `creating an exercise again after deleting it restores it`() = runTest {
        repository.refresh()
        repository.delete(landminePress.id)

        assertEquals(landminePress, repository.create("landmine press"))

        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
    }

    @Test
    fun `a name freed by a deletion can be given to another exercise`() = runTest {
        repository.refresh()
        val other = checkNotNull(repository.create("Other"))
        repository.sendChanges()
        api.changes.clear()

        repository.delete(landminePress.id)
        repository.rename(other.id, "Landmine Press")
        repository.sendChanges()

        assertEquals(listOf("delete ${landminePress.id}", "rename ${other.id} Landmine Press"), api.changes)
    }

    @Test
    fun `refused renames and deletions are dropped, and failed ones kept`() = runTest {
        for ((result, kept) in listOf(ApiResult.Rejected(409) to 0, ApiResult.ServerError to 1)) {
            dao.renames.value = listOf(ExerciseRenameEntity(testId(5), "Renamed"))
            dao.deleted.value = listOf(DeletedExerciseEntity(testId(6)))
            api.changeResult = result

            assertEquals(SyncResult.ServerError, repository.sendChanges())

            assertEquals(kept, dao.renames.value.size)
            assertEquals(kept, dao.deleted.value.size)
        }
    }

    @Test
    fun `a network error or missing session stops renames and deletions and keeps them`() = runTest {
        for ((result, expected) in listOf(
            ApiResult.NetworkError to SyncResult.NetworkError,
            ApiResult.Unauthorized to SyncResult.NotLoggedIn
        )) {
            dao.renames.value = listOf(ExerciseRenameEntity(testId(5), "Renamed"))
            dao.deleted.value = listOf(DeletedExerciseEntity(testId(6)))
            api.changes.clear()
            api.changeResult = result

            assertEquals(expected, repository.sendChanges())

            assertEquals(1, api.changes.size)
            assertEquals(1, dao.renames.value.size)
            assertEquals(1, dao.deleted.value.size)
        }
    }
}
