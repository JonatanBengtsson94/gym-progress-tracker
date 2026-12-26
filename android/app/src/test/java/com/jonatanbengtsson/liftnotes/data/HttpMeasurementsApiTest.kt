package com.jonatanbengtsson.liftnotes.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class HttpMeasurementsApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: HttpMeasurementsApi

    private val measurement = Measurement(
        id = Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d31"),
        measuredAt = Instant.parse("2026-09-30T06:30:00Z"),
        values = mapOf(MeasurementType.Weight to 82500, MeasurementType.LeftArm to 385)
    )
    private val olderMeasurement = Measurement(
        id = Uuid.parse("0199a5e0-7c1a-7b3e-9f2d-3a8c4e6b1d30"),
        measuredAt = Instant.parse("2026-09-23T06:30:00Z"),
        values = mapOf(MeasurementType.Weight to 83100)
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = ApiClient(server.url("").toString().removeSuffix("/"), FakeSessionRepository(SessionState.LoggedIn("session-123", 1, "alice")))
        api = HttpMeasurementsApi(client)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `getMeasurements lists the user's measurements`() = runTest {
        server.enqueue(MockResponse().setBody(contract("get_measurements.response.json")))

        assertEquals(ApiResult.Success(listOf(measurement, olderMeasurement)), api.getMeasurements())

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/measurements?user_id=1", request.path)
    }

    @Test
    fun `getMeasurementsOf lists some of the users' measurements and whose they are`() = runTest {
        server.enqueue(MockResponse().setBody(contract("get_measurements.response.json")))

        assertEquals(
            ApiResult.Success(listOf(LoggedBy(1, measurement), LoggedBy(1, olderMeasurement))),
            api.getMeasurementsOf(listOf(1, 2), until = measurement.measuredAt, limit = 30)
        )

        assertEquals("/measurements?user_id=1&user_id=2&until=2026-09-30T06:30:00Z&limit=30", server.takeRequest().path)
    }

    @Test
    fun `putMeasurement puts a measurement to its id`() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(contract("measurement.response.json")))

        assertEquals(ApiResult.Success(Unit), api.putMeasurement(measurement))

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/measurements/${measurement.id}", request.path)
        assertEquals(JSONObject(contract("put_measurement.request.json")).toKotlin(), JSONObject(request.body.readUtf8()).toKotlin())
    }

    @Test
    fun `deleteMeasurement deletes the measurement`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), api.deleteMeasurement(measurement.id))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/measurements/${measurement.id}", request.path)
    }
}
