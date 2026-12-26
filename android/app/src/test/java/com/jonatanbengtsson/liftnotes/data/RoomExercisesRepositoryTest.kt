package com.jonatanbengtsson.liftnotes.data

import com.jonatanbengtsson.liftnotes.data.local.CreatedExerciseEntity
import com.jonatanbengtsson.liftnotes.data.local.DeletedExerciseEntity
import com.jonatanbengtsson.liftnotes.data.local.ExerciseDao
import com.jonatanbengtsson.liftnotes.data.local.ExerciseEntity
import com.jonatanbengtsson.liftnotes.data.local.ExerciseRenameEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class RoomExercisesRepositoryTest {

    private class FakeExerciseDao : ExerciseDao {
        val exercises = MutableStateFlow(emptyList<ExerciseEntity>())
        val created = MutableStateFlow(emptyList<CreatedExerciseEntity>())

        override fun observeExercises() = exercises

        override suspend fun replaceExercises(exercises: List<ExerciseEntity>) {
            this.exercises.value = exercises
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

        override suspend fun deleteExercises() = error("Replaced as a whole by replaceExercises")
        override suspend fun insertExercises(exercises: List<ExerciseEntity>) = error("Replaced as a whole by replaceExercises")
    }

    private class FakeExercisesApi(var listResult: ApiResult<List<ServerExercise>>) : ExercisesApi {
        var listCalls = 0
        val sent = mutableListOf<Exercise>()

        /** Answers a create, by default storing the exercise as it was sent. */
        var onCreate: (Exercise) -> ApiResult<ServerExercise> = { ApiResult.Success(ServerExercise(it, isGlobal = false)) }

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

        override suspend fun createExercise(exercise: Exercise): ApiResult<ServerExercise> {
            sent += exercise
            changes += "create ${exercise.id}"
            return onCreate(exercise)
        }

        override suspend fun getExercises(): ApiResult<List<ServerExercise>> {
            listCalls++
            return listResult
        }
    }

    private val benchPress = Exercise(testId(1), "Bench Press (Barbell)")
    private val squat = Exercise(testId(2), "Squat (Barbell)")
    private val landminePress = Exercise(testId(3), "Landmine Press")

    private fun serverHas(global: List<Exercise>, own: List<Exercise>) =
        ApiResult.Success(global.map { ServerExercise(it, isGlobal = true) } + own.map { ServerExercise(it, isGlobal = false) })

    private val dao = FakeExerciseDao()
    private val api = FakeExercisesApi(serverHas(global = listOf(benchPress, squat), own = listOf(landminePress)))
    private val activeWorkoutRepository = FakeActiveWorkoutRepository()
    private val pendingWorkoutsRepository = FakePendingWorkoutsRepository()
    private val repository = RoomExercisesRepository(api, dao, activeWorkoutRepository, pendingWorkoutsRepository)

    @Test
    fun `the built-in exercises are listed as global until the first refresh`() = runTest {
        val created = checkNotNull(repository.create("Zercher Squat"))

        assertEquals(builtInExercises + created, repository.exercises.first())
        assertEquals(setOf(created.id), repository.ownExerciseIds.first())
        assertEquals(1, repository.pendingCount.first())

        repository.refresh()

        assertEquals(listOf(benchPress, landminePress, squat, created), repository.exercises.first())
    }

    @Test
    fun `the user's own exercises alone don't replace the built-in ones`() = runTest {
        dao.exercises.value = listOf(ExerciseEntity(landminePress.id, landminePress.name, isGlobal = false))

        assertEquals((builtInExercises + landminePress).toSet(), repository.exercises.first().toSet())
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
        api.listResult = serverHas(global = listOf(benchPress, squat), own = listOf(landminePress, Exercise(testId(4), "bench press (barbell)")))

        repository.refresh()

        assertEquals(
            listOf("Bench Press (Barbell)", "bench press (barbell)", "Landmine Press", "Squat (Barbell)"),
            repository.exercises.first().map { it.name }
        )
    }

    @Test
    fun `a refresh replaces what was stored`() = runTest {
        repository.refresh()
        api.listResult = serverHas(global = listOf(squat), own = emptyList())

        repository.refresh()

        assertEquals(listOf(squat), repository.exercises.first())
    }

    @Test
    fun `a failed refresh keeps what was stored`() = runTest {
        repository.refresh()

        for ((result, expected) in listOf(
            ApiResult.NetworkError to RefreshResult.NetworkError,
            ApiResult.ServerError to RefreshResult.ServerError,
            ApiResult.Unauthorized to RefreshResult.NotLoggedIn
        )) {
            api.listResult = result

            assertEquals(expected, repository.refresh())
            assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
        }
    }

    private val builtInSquat = builtInExercises.single { it.name == squat.name }

    @Test
    fun `sending puts the server's exercises in place of the built-in ones in the workouts`() = runTest {
        activeWorkoutRepository.workout.value = ActiveWorkout(exercises = listOf(WorkoutExerciseEntry(builtInSquat)))
        pendingWorkoutsRepository.add(savedWorkout(builtInSquat))

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(WorkoutExerciseEntry(squat)), activeWorkoutRepository.workout.value?.exercises)
        assertEquals(listOf(savedWorkout(squat)), pendingWorkoutsRepository.workouts.value)
        assertEquals(emptyList<String>(), api.changes)
    }

    @Test
    fun `a built-in exercise in a workout is replaced also after the server's are stored`() = runTest {
        repository.refresh()
        pendingWorkoutsRepository.add(savedWorkout(builtInSquat))

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(savedWorkout(squat)), pendingWorkoutsRepository.workouts.value)
    }

    @Test
    fun `a built-in exercise the server doesn't have is created as the user's own if a workout has it`() = runTest {
        api.listResult = serverHas(global = listOf(benchPress), own = emptyList())
        pendingWorkoutsRepository.add(savedWorkout(builtInSquat))

        assertEquals(SyncResult.Success, repository.sendChanges())

        val created = api.sent.single()
        assertEquals(squat.name, created.name)
        // Another user of the server may have created it from the same built-in exercise.
        assertNotEquals(builtInSquat.id, created.id)
        assertEquals(listOf(savedWorkout(created)), pendingWorkoutsRepository.workouts.value)
        assertEquals(setOf(created.id), repository.ownExerciseIds.first())
    }

    @Test
    fun `built-in exercises stay in the workouts until the server's can be fetched`() = runTest {
        pendingWorkoutsRepository.add(savedWorkout(builtInSquat))

        for ((result, expected) in listOf(
            ApiResult.NetworkError to SyncResult.NetworkError,
            ApiResult.ServerError to SyncResult.ServerError,
            ApiResult.Unauthorized to SyncResult.NotLoggedIn
        )) {
            api.listResult = result

            assertEquals(expected, repository.sendChanges())
            assertEquals(listOf(savedWorkout(builtInSquat)), pendingWorkoutsRepository.workouts.value)
            assertEquals(emptyList<String>(), api.changes)
        }
    }

    @Test
    fun `sending doesn't fetch the exercises once they're stored`() = runTest {
        repository.sendChanges()

        repository.sendChanges()

        assertEquals(1, api.listCalls)
    }

    @Test
    fun `a created exercise the server has as a global one becomes global`() = runTest {
        repository.refresh()
        repository.create("Pec Deck")
        val pecDeck = Exercise(testId(9), "Pec Deck")
        api.onCreate = { ApiResult.Success(ServerExercise(pecDeck, isGlobal = true)) }

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(benchPress, landminePress, pecDeck, squat), repository.exercises.first())
        assertEquals(setOf(landminePress.id), repository.ownExerciseIds.first())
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
        assertEquals(listOf(benchPress, landminePress, squat, created), repository.exercises.first())
        assertEquals(setOf(landminePress.id, created.id), repository.ownExerciseIds.first())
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
        api.onCreate = { ApiResult.Success(ServerExercise(landminePress, isGlobal = false)) }

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(WorkoutExerciseEntry(landminePress)), activeWorkoutRepository.workout.value?.exercises)
        assertEquals(
            listOf(WorkoutExercise(landminePress.id, landminePress.name, sets)),
            pendingWorkoutsRepository.workouts.value.single().workout.exercises
        )
        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
    }

    @Test
    fun `a refused or failed exercise is kept and the rest are sent`() = runTest {
        for (failure in listOf(ApiResult.ServerError, ApiResult.Rejected(409))) {
            dao.created.value = listOf(CreatedExerciseEntity(testId(5), "Refused"), CreatedExerciseEntity(testId(6), "Accepted"))
            api.onCreate = { if (it.name == "Refused") failure else ApiResult.Success(ServerExercise(it, isGlobal = false)) }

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
        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
    }

    @Test
    fun `an exercise a workout that isn't saved yet needs is created before it's deleted`() = runTest {
        repository.refresh()
        val created = checkNotNull(repository.create("Zercher Squat"))

        repository.delete(created.id, isInUnsavedWorkout = true)

        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
        assertEquals(SyncResult.Success, repository.sendChanges())
        assertEquals(listOf("create ${created.id}", "delete ${created.id}"), api.changes)
    }

    @Test
    fun `an exercise a saved workout needs is created before it's deleted`() = runTest {
        repository.refresh()
        val created = checkNotNull(repository.create("Zercher Squat"))
        pendingWorkoutsRepository.add(savedWorkout(created))

        repository.delete(created.id)

        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
        assertEquals(SyncResult.Success, repository.sendChanges())
        assertEquals(listOf("create ${created.id}", "delete ${created.id}"), api.changes)
        assertEquals(listOf(benchPress, landminePress, squat), repository.exercises.first())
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
