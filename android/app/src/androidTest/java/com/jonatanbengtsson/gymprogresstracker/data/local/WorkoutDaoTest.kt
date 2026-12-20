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
class WorkoutDaoTest {

    private lateinit var database: GymDatabase
    private lateinit var dao: WorkoutDao

    private val pushDay = WorkoutEntity(
        workoutId = testId(20),
        templateId = testId(10),
        name = "Push Day",
        startedAt = Instant.parse("2026-09-30T17:00:00Z"),
        completedAt = Instant.parse("2026-09-30T18:00:00Z")
    )
    private val legDay = pushDay.copy(workoutId = testId(21), templateId = testId(11), name = "Leg Day")
    private val pushDaySets = listOf(
        WorkoutSetEntity(testId(20), position = 0, exerciseId = testId(1), exerciseName = "Bench Press (Barbell)", reps = 8, weightGrams = 60000),
        WorkoutSetEntity(testId(20), position = 1, exerciseId = testId(1), exerciseName = "Bench Press (Barbell)", reps = 6, weightGrams = 62500)
    )
    private val legDaySet =
        WorkoutSetEntity(testId(21), position = 0, exerciseId = testId(2), exerciseName = "Squat (Barbell)", reps = 5, weightGrams = 100000)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java).build()
        dao = database.workoutDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun storedWorkoutsAreReadBackWithTheirSets() = runTest {
        dao.replaceWorkouts(listOf(pushDay, legDay), pushDaySets + legDaySet)

        val workouts = dao.observeWorkouts().first().associateBy { it.workout }

        assertEquals(setOf(pushDay, legDay), workouts.keys)
        assertEquals(pushDaySets, workouts.getValue(pushDay).sets.sortedBy { it.position })
        assertEquals(listOf(legDaySet), workouts.getValue(legDay).sets)
    }

    @Test
    fun replacingTheWorkoutsLeavesNothingOfTheOldOnes() = runTest {
        dao.replaceWorkouts(listOf(pushDay), pushDaySets)

        dao.replaceWorkouts(listOf(pushDay, legDay), listOf(legDaySet))

        val workouts = dao.observeWorkouts().first().toSet()
        assertEquals(setOf(WorkoutWithSets(pushDay, emptyList()), WorkoutWithSets(legDay, listOf(legDaySet))), workouts)
    }

    @Test
    fun storingAWorkoutAgainReplacesItAndItsSetsAndKeepsTheOthers() = runTest {
        dao.replaceWorkouts(listOf(pushDay, legDay), pushDaySets + legDaySet)
        val longer = pushDay.copy(completedAt = Instant.parse("2026-09-30T18:30:00Z"))

        dao.replaceWorkout(longer, pushDaySets.take(1))

        val workouts = dao.observeWorkouts().first().toSet()
        assertEquals(setOf(WorkoutWithSets(longer, pushDaySets.take(1)), WorkoutWithSets(legDay, listOf(legDaySet))), workouts)
    }

    @Test
    fun aWorkoutIsMarkedAsDeletedUntilUnmarked() = runTest {
        dao.markDeleted(DeletedWorkoutEntity(testId(20)))
        dao.markDeleted(DeletedWorkoutEntity(testId(20)))
        assertEquals(listOf(DeletedWorkoutEntity(testId(20))), dao.observeDeletedWorkouts().first())

        dao.unmarkDeleted(testId(20))
        assertEquals(emptyList<DeletedWorkoutEntity>(), dao.observeDeletedWorkouts().first())
    }

    @Test
    fun replacingTheWorkoutsUnmarksTheDeletedOnesNotAmongThem() = runTest {
        dao.markDeleted(DeletedWorkoutEntity(testId(20)))
        dao.markDeleted(DeletedWorkoutEntity(testId(21)))

        dao.replaceWorkouts(listOf(legDay), listOf(legDaySet))

        assertEquals(listOf(DeletedWorkoutEntity(testId(21))), dao.observeDeletedWorkouts().first())
    }
}
