package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import com.jonatanbengtsson.gymprogresstracker.data.FakeMeasurementsRepository
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class EditMeasurementViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = Instant.parse("2026-10-05T06:30:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val saved = Measurement(
        id = testId(1),
        measuredAt = Instant.parse("2026-09-30T06:30:00Z"),
        values = mapOf(MeasurementType.Weight to 82500, MeasurementType.LeftArm to 385)
    )
    private val repository = FakeMeasurementsRepository()

    private fun newMeasurement() = EditMeasurementViewModel(null, repository, clock)

    private fun savedMeasurement(): EditMeasurementViewModel {
        repository.measurements.value = listOf(saved.copy(id = testId(2), values = mapOf(MeasurementType.Waist to 850)), saved)
        return EditMeasurementViewModel(saved.id, repository, clock)
    }

    @Test
    fun `a new measurement is saved as measured now, in grams and millimeters`() {
        val viewModel = newMeasurement()
        viewModel.updateInput(MeasurementType.Weight, "82,5")
        viewModel.updateInput(MeasurementType.LeftArm, "38.5")
        viewModel.updateInput(MeasurementType.Waist, "")

        viewModel.save()

        val measurement = repository.saves.single()
        assertEquals(now, measurement.measuredAt)
        assertEquals(mapOf(MeasurementType.Weight to 82500, MeasurementType.LeftArm to 385), measurement.values)
        assertFalse(viewModel.uiState.isDone)

        repository.saveDone.complete(Unit)

        assertTrue(viewModel.uiState.isDone)
    }

    @Test
    fun `another measurement can be logged after a new one was saved`() {
        val viewModel = newMeasurement()
        repository.saveDone.complete(Unit)
        viewModel.updateInput(MeasurementType.Weight, "82.5")
        viewModel.save()
        viewModel.save()

        viewModel.startNew()

        assertEquals(EditMeasurementUiState(), viewModel.uiState)
        viewModel.updateInput(MeasurementType.Waist, "85")
        viewModel.save()
        assertEquals(
            listOf(mapOf(MeasurementType.Weight to 82500), mapOf(MeasurementType.Waist to 850)),
            repository.saves.map { it.values }
        )
        assertEquals(2, repository.saves.map { it.id }.distinct().size)
    }

    @Test
    fun `a saved measurement starts from its values in kg and cm`() {
        val viewModel = savedMeasurement()

        assertEquals(mapOf(MeasurementType.Weight to "82.5", MeasurementType.LeftArm to "38.5"), viewModel.uiState.inputs)
        assertEquals(saved.measuredAt, viewModel.uiState.measuredAt)
        assertFalse(viewModel.uiState.isLoading)
        assertFalse(viewModel.uiState.hasChanges)
    }

    @Test
    fun `editing keeps the id and time, and removes emptied values`() {
        val viewModel = savedMeasurement()
        viewModel.updateInput(MeasurementType.Weight, "82")
        viewModel.updateInput(MeasurementType.LeftArm, "")

        viewModel.save()

        assertEquals(listOf(saved.copy(values = mapOf(MeasurementType.Weight to 82000))), repository.saves)
    }

    @Test
    fun `saving without having changed anything just closes`() {
        val viewModel = savedMeasurement()
        viewModel.updateInput(MeasurementType.Weight, "82,50")

        viewModel.save()

        assertEquals(emptyList<Measurement>(), repository.saves)
        assertTrue(viewModel.uiState.isDone)
    }

    @Test
    fun `saving twice before the first is done saves once`() {
        val viewModel = newMeasurement()
        viewModel.updateInput(MeasurementType.Weight, "82.5")

        viewModel.save()
        viewModel.save()

        assertEquals(1, repository.saves.size)
    }

    @Test
    fun `deletes a saved measurement`() {
        val viewModel = savedMeasurement()

        viewModel.delete()

        assertEquals(listOf(saved.id), repository.deletions)
        assertTrue(viewModel.uiState.isDone)
    }

    @Test
    fun `ignores input that isn't a weight or length`() {
        val viewModel = newMeasurement()
        viewModel.updateInput(MeasurementType.Weight, "82.55")
        viewModel.updateInput(MeasurementType.LeftArm, "38.5")

        viewModel.updateInput(MeasurementType.Weight, "82.555")
        viewModel.updateInput(MeasurementType.Weight, "-82")
        viewModel.updateInput(MeasurementType.LeftArm, "38.55")
        viewModel.updateInput(MeasurementType.LeftArm, "1000")

        assertEquals(mapOf(MeasurementType.Weight to "82.55", MeasurementType.LeftArm to "38.5"), viewModel.uiState.inputs)
    }

    @Test
    fun `can't save without a value, or with something that isn't one`() {
        val viewModel = newMeasurement()
        assertFalse(viewModel.uiState.canSave)

        viewModel.updateInput(MeasurementType.LeftArm, "38.5")
        assertTrue(viewModel.uiState.canSave)

        for (text in listOf("0", "0,0", ",")) {
            viewModel.updateInput(MeasurementType.Weight, text)

            assertTrue(viewModel.uiState.isInvalid(MeasurementType.Weight))
            viewModel.save()
            assertEquals(emptyList<Measurement>(), repository.saves)
        }
    }
}
