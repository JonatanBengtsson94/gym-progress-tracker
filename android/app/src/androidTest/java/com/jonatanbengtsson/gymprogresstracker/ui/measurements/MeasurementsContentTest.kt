package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class MeasurementsContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val measurement = Measurement(
        testId(1),
        Instant.parse("2026-10-05T12:00:00Z"),
        mapOf(MeasurementType.LeftArm to 385, MeasurementType.Weight to 82500)
    )
    private var uiState by mutableStateOf(MeasurementsUiState())
    private var newMeasurement by mutableStateOf(EditMeasurementUiState())
    private val opened = mutableListOf<Uuid>()

    /** Saving adds [measurement] to the ones shown, whatever has been typed. */
    private fun setContent(measurements: List<Measurement>?) {
        uiState = MeasurementsUiState(measurements)
        composeRule.setContent {
            GymProgressTrackerTheme {
                MeasurementsContent(
                    uiState = uiState,
                    newMeasurement = newMeasurement,
                    onInputChange = { type, text -> newMeasurement = newMeasurement.copy(inputs = newMeasurement.inputs + (type to text)) },
                    onSave = {
                        uiState = MeasurementsUiState(listOf(measurement))
                        newMeasurement = newMeasurement.copy(isDone = true)
                    },
                    onStartNew = { newMeasurement = EditMeasurementUiState() },
                    onMeasurementClick = { opened += it }
                )
            }
        }
    }

    private fun str(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun openTab(@StringRes title: Int) = composeRule.onNodeWithText(str(title)).performClick()

    @Test
    fun opensOnTheFormAndShowsTheHistoryOnceSaved() {
        setContent(emptyList())

        composeRule.onNodeWithText(str(R.string.measurement_weight)).performTextInput("82.5")
        composeRule.onNodeWithText(str(R.string.measurements_save)).performClick()

        composeRule.onNodeWithText("2 measurements").assertIsDisplayed()
        openTab(R.string.measurements_tab_log)
        composeRule.onNodeWithText("82.5").assertDoesNotExist()
    }

    @Test
    fun theHistorySaysWhenThereAreNone() {
        setContent(emptyList())

        openTab(R.string.measurements_tab_history)

        composeRule.onNodeWithText(str(R.string.measurements_empty)).assertIsDisplayed()
    }

    @Test
    fun beforeTheyHaveBeenReadNothingClaimsThereAreNone() {
        setContent(measurements = null)

        openTab(R.string.measurements_tab_history)

        composeRule.onNodeWithText(str(R.string.measurements_empty)).assertDoesNotExist()
    }

    @Test
    fun aMeasurementInTheHistoryOpensWhenTapped() {
        setContent(listOf(measurement))
        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()).format(measurement.measuredAt)

        openTab(R.string.measurements_tab_history)
        composeRule.onNodeWithText(date).performClick()

        assertEquals(listOf(measurement.id), opened)
    }

    @Test
    fun expandingAMeasurementListsItsValuesWithoutOpeningIt() {
        setContent(listOf(measurement))
        openTab(R.string.measurements_tab_history)
        composeRule.onNodeWithText("82.5 kg").assertDoesNotExist()

        composeRule.onNodeWithText("2 measurements").performClick()

        for (text in listOf("Weight", "82.5 kg", "Left arm", "38.5 cm")) composeRule.onNodeWithText(text).assertIsDisplayed()
        assertEquals(emptyList<Uuid>(), opened)

        composeRule.onNodeWithText("2 measurements").performClick()

        composeRule.onNodeWithText("82.5 kg").assertDoesNotExist()
    }

    @Test
    fun aSingleValueIsShownWithoutExpanding() {
        setContent(listOf(measurement.copy(values = mapOf(MeasurementType.Weight to 82500))))

        openTab(R.string.measurements_tab_history)

        composeRule.onNodeWithText("Weight 82.5 kg").assertIsDisplayed()
        composeRule.onNodeWithText("1 measurement").assertDoesNotExist()
    }
}
