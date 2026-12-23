package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementUnit
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementsRepository
import com.jonatanbengtsson.gymprogresstracker.ui.workout.WEIGHT_INPUT
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import kotlin.uuid.Uuid

data class EditMeasurementUiState(
    /** True until the measurement has been read from disk. */
    val isLoading: Boolean = false,
    /** When it was measured, or null for a new measurement. */
    val measuredAt: Instant? = null,
    /** What has been typed so far, as text so partial input like "82," survives until it's finished. */
    val inputs: Map<MeasurementType, String> = emptyMap(),
    /** The values as they are saved, in grams or millimeters depending on the type. */
    val savedValues: Map<MeasurementType, Int> = emptyMap(),
    val isSaving: Boolean = false,
    /** True once the measurement has been saved or deleted. */
    val isDone: Boolean = false
) {
    /** What has been typed that can be saved, in grams or millimeters depending on the type. */
    val values: Map<MeasurementType, Int>
        get() = inputs.mapValues { (type, text) -> type.unit.parse(text) ?: 0 }.filterValues { it > 0 }

    val hasChanges: Boolean get() = values != savedValues

    val canSave: Boolean get() = !isLoading && !isSaving && !isDone && values.isNotEmpty() && inputs.keys.none(::isInvalid)

    /** True if something that isn't a measurement has been typed for [type], such as "0". */
    fun isInvalid(type: MeasurementType): Boolean = !inputs[type].isNullOrEmpty() && type !in values
}

/** Edits the user's measurement [measurementId], or logs a new one if it's null. Nothing is changed until [save] or [delete]. */
class EditMeasurementViewModel(
    private val measurementId: Uuid?,
    private val measurementsRepository: MeasurementsRepository,
    private val clock: Clock = Clock.systemDefaultZone()
) : ViewModel() {

    var uiState by mutableStateOf(EditMeasurementUiState(isLoading = measurementId != null))
        private set

    init {
        if (measurementId != null) {
            viewModelScope.launch {
                val measurement = measurementsRepository.measurements
                    .mapNotNull { measurements -> measurements.find { it.id == measurementId } }
                    .first()
                uiState = EditMeasurementUiState(
                    measuredAt = measurement.measuredAt,
                    inputs = measurement.values.mapValues { (type, value) -> type.unit.format(value) },
                    savedValues = measurement.values
                )
            }
        }
    }

    /** Ignores input that isn't a number with as many decimals as can be typed for the type's unit. */
    fun updateInput(type: MeasurementType, text: String) {
        if (uiState.isLoading || uiState.isSaving || !type.unit.input.matches(text)) return
        uiState = uiState.copy(inputs = uiState.inputs + (type to text))
    }

    /** Saves the measurement on the device, for syncing to the server later. A new one was measured now. */
    fun save() {
        if (!uiState.canSave) return
        uiState = uiState.copy(isSaving = true)
        viewModelScope.launch {
            if (uiState.hasChanges) {
                measurementsRepository.save(
                    Measurement(measurementId ?: Uuid.random(), uiState.measuredAt ?: clock.instant(), uiState.values)
                )
            }
            uiState = uiState.copy(isSaving = false, isDone = true)
        }
    }

    /** Empties the form after a new measurement has been saved, to log another. */
    fun startNew() {
        uiState = EditMeasurementUiState()
    }

    /** Deletes the measurement on the device, for syncing to the server later. Does nothing for a new one. */
    fun delete() {
        if (measurementId == null || uiState.isSaving) return
        uiState = uiState.copy(isSaving = true)
        viewModelScope.launch {
            measurementsRepository.delete(measurementId)
            uiState = uiState.copy(isSaving = false, isDone = true)
        }
    }

    companion object {
        fun factory(measurementId: Uuid?): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditMeasurementViewModel(measurementId, appContainer.measurementsRepository) }
        }
    }
}

/** What can be typed as a length: cm with at most one decimal. */
private val LENGTH_INPUT = Regex("""\d{0,3}([.,]\d?)?""")

private val MeasurementUnit.input: Regex
    get() = when (this) {
        MeasurementUnit.Kilograms -> WEIGHT_INPUT
        MeasurementUnit.Centimeters -> LENGTH_INPUT
    }
