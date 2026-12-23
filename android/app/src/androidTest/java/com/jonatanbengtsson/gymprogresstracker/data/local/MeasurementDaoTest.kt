package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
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
class MeasurementDaoTest {

    private lateinit var database: GymDatabase
    private lateinit var dao: MeasurementDao

    private val oldest = MeasurementEntity(testId(3), Instant.parse("2026-09-16T06:30:00Z"), mapOf(MeasurementType.Weight to 84000))
    private val middle = MeasurementEntity(testId(1), Instant.parse("2026-09-23T06:30:00Z"), mapOf(MeasurementType.Weight to 83100))
    private val newest = MeasurementEntity(
        testId(2),
        Instant.parse("2026-09-30T06:30:00Z"),
        mapOf(MeasurementType.Weight to 82500, MeasurementType.LeftArm to 385)
    )

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java).build()
        dao = database.measurementDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun measurements() = dao.observeMeasurements().first()

    private fun saved(measurement: MeasurementEntity) = PendingMeasurementEntity(measurement, isDeleted = false)

    private fun deleted(measurement: MeasurementEntity) = PendingMeasurementEntity(measurement, isDeleted = true)

    @Test
    fun pendingChangesShowInPlaceOfTheStoredMeasurementsNewestFirst() = runTest {
        val edited = middle.copy(values = mapOf(MeasurementType.Waist to 850))
        dao.replaceStored(listOf(oldest, middle))

        dao.upsertPending(saved(edited))
        dao.upsertPending(saved(newest))
        dao.upsertPending(deleted(oldest))

        assertEquals(listOf(newest, edited), measurements())
        assertEquals(listOf(deleted(oldest), saved(edited), saved(newest)), dao.observePending().first())
    }

    @Test
    fun changingAPendingMeasurementAgainReplacesTheChange() = runTest {
        dao.upsertPending(saved(newest))

        dao.upsertPending(deleted(newest))

        assertEquals(listOf(deleted(newest)), dao.observePending().first())
    }

    @Test
    fun appliedChangesAreStoredAndNoLongerPending() = runTest {
        dao.replaceStored(listOf(oldest, middle))
        val edited = middle.copy(values = newest.values)
        val changes = listOf(deleted(oldest), saved(edited), saved(newest))
        changes.forEach { dao.upsertPending(it) }

        changes.forEach { dao.applyPending(it) }

        assertEquals(emptyList<PendingMeasurementEntity>(), dao.observePending().first())
        assertEquals(listOf(newest, edited), measurements())
    }

    @Test
    fun aChangeMadeSinceTheAppliedOneStaysPending() = runTest {
        for (newer in listOf(saved(newest.copy(values = middle.values)), deleted(newest))) {
            dao.upsertPending(newer)

            dao.applyPending(saved(newest))

            assertEquals(listOf(newer), dao.observePending().first())
        }
    }

    @Test
    fun replacingTheStoredMeasurementsKeepsThePendingChanges() = runTest {
        dao.replaceStored(listOf(oldest))
        dao.upsertPending(saved(newest))

        dao.replaceStored(listOf(middle))

        assertEquals(listOf(newest, middle), measurements())
    }
}
