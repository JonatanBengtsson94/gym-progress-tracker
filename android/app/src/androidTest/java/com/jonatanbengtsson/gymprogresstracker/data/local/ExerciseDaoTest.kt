package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jonatanbengtsson.gymprogresstracker.data.testId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ExerciseDaoTest {

    private lateinit var database: GymDatabase
    private lateinit var dao: ExerciseDao

    private val squat = ExerciseEntity(exerciseId = testId(1), name = "Squat (Barbell)", isGlobal = true)
    private val benchPress = ExerciseEntity(exerciseId = testId(2), name = "Bench Press (Barbell)", isGlobal = true)
    private val landminePress = ExerciseEntity(exerciseId = testId(3), name = "Landmine Press", isGlobal = false)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java).build()
        dao = database.exerciseDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun stored() = dao.observeExercises().first().toSet()

    @Test
    fun aNewDatabaseHasNoExercises() = runTest {
        assertEquals(emptySet<ExerciseEntity>(), stored())
    }

    @Test
    fun storedExercisesAreReadBack() = runTest {
        dao.replaceExercises(isGlobal = true, listOf(squat, benchPress))
        dao.replaceExercises(isGlobal = false, listOf(landminePress))

        assertEquals(setOf(squat, benchPress, landminePress), stored())
    }

    @Test
    fun replacingTheGlobalExercisesKeepsTheUsersOwn() = runTest {
        dao.replaceExercises(isGlobal = true, listOf(squat, benchPress))
        dao.replaceExercises(isGlobal = false, listOf(landminePress))

        dao.replaceExercises(isGlobal = true, listOf(squat))

        assertEquals(setOf(squat, landminePress), stored())
    }

    @Test
    fun replacingTheUsersOwnKeepsTheGlobalExercises() = runTest {
        dao.replaceExercises(isGlobal = true, listOf(squat, benchPress))
        dao.replaceExercises(isGlobal = false, listOf(landminePress))

        dao.replaceExercises(isGlobal = false, emptyList())

        assertEquals(setOf(squat, benchPress), stored())
    }

    @Test
    fun replacingACreatedExerciseStoresTheServersInItsPlace() = runTest {
        dao.insertCreatedExercise(CreatedExerciseEntity(testId(4), "landmine press"))
        dao.insertCreatedExercise(CreatedExerciseEntity(testId(5), "Zercher Squat"))

        dao.replaceCreatedExercise(testId(4), landminePress)

        assertEquals(listOf(CreatedExerciseEntity(testId(5), "Zercher Squat")), dao.observeCreatedExercises().first())
        assertEquals(setOf(landminePress), stored())
    }

    @Test
    fun replacingACreatedExerciseWithAGlobalOneKeepsItGlobal() = runTest {
        dao.replaceExercises(isGlobal = true, listOf(squat))
        dao.insertCreatedExercise(CreatedExerciseEntity(testId(4), "squat (barbell)"))

        dao.replaceCreatedExercise(testId(4), squat.copy(isGlobal = false))

        assertEquals(setOf(squat), stored())
    }

    @Test
    fun anExerciseStoredAsTheUsersOwnBecomesGlobalWhenTheServerListsItAsSuch() = runTest {
        dao.replaceExercises(isGlobal = false, listOf(squat.copy(isGlobal = false)))

        dao.replaceExercises(isGlobal = true, listOf(squat))

        assertEquals(setOf(squat), stored())
    }

    @Test
    fun anAppliedRenameIsStoredAndOnlyRemovedIfItsTheLatest() = runTest {
        dao.replaceExercises(isGlobal = false, listOf(landminePress))
        val first = ExerciseRenameEntity(landminePress.exerciseId, "Landmine Row")
        val second = first.copy(name = "Landmine Squat")
        dao.upsertRename(first)
        dao.upsertRename(second)

        dao.applyRename(first)
        assertEquals(setOf(landminePress.copy(name = "Landmine Row")), stored())
        assertEquals(listOf(second), dao.observeRenames().first())

        dao.applyRename(second)
        assertEquals(setOf(landminePress.copy(name = "Landmine Squat")), stored())
        assertEquals(emptyList<ExerciseRenameEntity>(), dao.observeRenames().first())
    }

    @Test
    fun anAppliedDeletionRemovesTheExerciseAndItsRename() = runTest {
        dao.replaceExercises(isGlobal = true, listOf(squat))
        dao.replaceExercises(isGlobal = false, listOf(landminePress))
        dao.upsertRename(ExerciseRenameEntity(landminePress.exerciseId, "Landmine Row"))
        dao.markDeleted(DeletedExerciseEntity(landminePress.exerciseId))
        dao.markDeleted(DeletedExerciseEntity(landminePress.exerciseId))

        dao.applyDeletion(landminePress.exerciseId)

        assertEquals(setOf(squat), stored())
        assertEquals(emptyList<ExerciseRenameEntity>(), dao.observeRenames().first())
        assertEquals(emptyList<DeletedExerciseEntity>(), dao.observeDeletedExercises().first())
    }

    @Test
    fun renamingInStoredSetsChangesOnlyTheExercisesOwn() = runTest {
        val start = Instant.parse("2026-10-04T17:00:00Z")
        val end = Instant.parse("2026-10-04T18:00:00Z")
        database.workoutDao().replaceWorkout(
            WorkoutEntity(testId(20), testId(10), "Push day", start, end),
            listOf(
                WorkoutSetEntity(testId(20), 0, landminePress.exerciseId, landminePress.name, 5, 40000),
                WorkoutSetEntity(testId(20), 1, squat.exerciseId, squat.name, 5, 100000)
            )
        )
        database.templateDao().replaceTemplates(
            listOf(TemplateEntity(testId(10), "Push day", 0, TemplateLatestWorkout(testId(20), start, end))),
            listOf(TemplateSetEntity(testId(10), 0, landminePress.exerciseId, landminePress.name, 5, 40000))
        )

        dao.renameInStoredSets(landminePress.exerciseId, "Landmine Row")

        val workoutSets = database.workoutDao().observeWorkouts().first().single().sets.sortedBy { it.position }
        assertEquals(listOf("Landmine Row", squat.name), workoutSets.map { it.exerciseName })
        assertEquals("Landmine Row", database.templateDao().observeTemplates().first().single().sets.single().exerciseName)
    }
}
