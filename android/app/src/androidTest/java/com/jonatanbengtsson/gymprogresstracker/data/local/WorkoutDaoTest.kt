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
    fun replacingTheWorkoutsLeavesNothingOfTheOldOnes() = runTest {
        dao.replaceWorkouts(listOf(pushDay))

        dao.replaceWorkouts(listOf(legDay))

        assertEquals(listOf(legDay), dao.observeWorkouts().first())
    }

    @Test
    fun storingAWorkoutAgainReplacesItAndKeepsTheOthers() = runTest {
        dao.replaceWorkouts(listOf(pushDay, legDay))
        val longer = pushDay.copy(completedAt = Instant.parse("2026-09-30T18:30:00Z"))

        dao.upsertWorkout(longer)

        assertEquals(setOf(longer, legDay), dao.observeWorkouts().first().toSet())
    }
}
