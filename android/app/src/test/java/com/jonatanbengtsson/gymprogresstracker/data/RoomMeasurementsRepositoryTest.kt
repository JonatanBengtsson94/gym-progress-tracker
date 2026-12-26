package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.MeasurementEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.PendingMeasurementEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class RoomMeasurementsRepositoryTest {

    /** Answers each put with what [putResult] returns for it, after calling [onPut]. */
    private class FakeMeasurementsApi : MeasurementsApi {
        var putResult: (Measurement) -> ApiResult<Unit> = { ApiResult.Success(Unit) }
        var onPut: suspend () -> Unit = {}
        var listResult: ApiResult<List<Measurement>> = ApiResult.Success(emptyList())
        val puts = mutableListOf<Measurement>()
        val deletions = mutableListOf<Uuid>()

        override suspend fun getMeasurements() = listResult

        override suspend fun getMeasurementsOf(userIds: Collection<Int>, until: Instant?, limit: Int?) = ApiResult.ServerError

        override suspend fun putMeasurement(measurement: Measurement): ApiResult<Unit> {
            puts += measurement
            onPut()
            return putResult(measurement)
        }

        override suspend fun deleteMeasurement(measurementId: Uuid): ApiResult<Unit> {
            deletions += measurementId
            return ApiResult.Success(Unit)
        }
    }

    private val api = FakeMeasurementsApi()
    private val dao = FakeMeasurementDao()
    private val repository = RoomMeasurementsRepository(api, dao)

    private val older = Measurement(testId(1), Instant.parse("2026-09-23T06:30:00Z"), mapOf(MeasurementType.Weight to 83100))
    private val newer = Measurement(
        testId(2),
        Instant.parse("2026-09-30T06:30:00Z"),
        mapOf(MeasurementType.Weight to 82500, MeasurementType.LeftArm to 385)
    )

    private fun Measurement.toEntity() = MeasurementEntity(id, measuredAt, values)

    private suspend fun measurements() = repository.measurements.first()

    @Test
    fun `saved measurements show newest first before they're sent`() = runTest {
        repository.save(newer)
        repository.save(older)

        assertEquals(listOf(newer, older), measurements())
        assertEquals(2, repository.pendingCount.first())
    }

    @Test
    fun `saving a measurement again replaces it`() = runTest {
        dao.stored.value = listOf(older.toEntity(), newer.toEntity())
        val edited = newer.copy(values = mapOf(MeasurementType.Weight to 82000))

        repository.save(edited)

        assertEquals(listOf(edited, older), measurements())
    }

    @Test
    fun `a deleted measurement is gone before the server has been told`() = runTest {
        dao.stored.value = listOf(older.toEntity(), newer.toEntity())

        repository.delete(newer.id)

        assertEquals(listOf(older), measurements())
        assertEquals(1, repository.pendingCount.first())
    }

    @Test
    fun `sends the saved measurements oldest first and deletes the deleted ones`() = runTest {
        val deleted = older.copy(id = testId(3))
        dao.stored.value = listOf(deleted.toEntity())
        repository.save(newer)
        repository.save(older)
        repository.delete(deleted.id)

        assertEquals(SyncResult.Success, repository.sendChanges())

        assertEquals(listOf(older, newer), api.puts)
        assertEquals(listOf(deleted.id), api.deletions)
        assertEquals(0, repository.pendingCount.first())
        assertEquals(listOf(newer, older), measurements())
    }

    @Test
    fun `a measurement changed or deleted while it's being sent stays pending`() = runTest {
        val edited = newer.copy(values = mapOf(MeasurementType.Weight to 82000))
        for (change in listOf<suspend () -> Unit>({ repository.save(edited) }, { repository.delete(newer.id) })) {
            repository.save(newer)
            api.onPut = change

            repository.sendChanges()

            assertEquals(1, repository.pendingCount.first())
        }
        assertEquals(PendingMeasurementEntity(newer.toEntity(), isDeleted = true), dao.pending.value.single())
        assertEquals(emptyList<Measurement>(), measurements())
    }

    @Test
    fun `a rejected measurement stays pending and the others are sent`() = runTest {
        repository.save(older)
        repository.save(newer)
        api.putResult = { if (it == older) ApiResult.Rejected(400) else ApiResult.Success(Unit) }

        assertEquals(SyncResult.ServerError, repository.sendChanges())

        assertEquals(listOf(PendingMeasurementEntity(older.toEntity(), isDeleted = false)), dao.pending.value)
    }

    @Test
    fun `a network error or missing session stops the sending and keeps the changes`() = runTest {
        repository.save(older)
        repository.save(newer)

        for ((result, expected) in listOf(ApiResult.NetworkError to SyncResult.NetworkError, ApiResult.Unauthorized to SyncResult.NotLoggedIn)) {
            api.puts.clear()
            api.putResult = { result }

            assertEquals(expected, repository.sendChanges())

            assertEquals(1, api.puts.size)
            assertEquals(2, repository.pendingCount.first())
        }
    }

    @Test
    fun `refreshing replaces the stored measurements and keeps the pending changes`() = runTest {
        val onlyOnDevice = older.copy(id = testId(3))
        dao.stored.value = listOf(onlyOnDevice.toEntity())
        repository.save(newer)
        api.listResult = ApiResult.Success(listOf(newer.copy(values = mapOf(MeasurementType.Weight to 90000)), older))

        assertEquals(RefreshResult.Success, repository.refresh())

        assertEquals(listOf(newer, older), measurements())
    }

    @Test
    fun `a failed refresh keeps what's stored`() = runTest {
        dao.stored.value = listOf(older.toEntity())
        api.listResult = ApiResult.NetworkError

        assertEquals(RefreshResult.NetworkError, repository.refresh())

        assertEquals(listOf(older), measurements())
    }
}
