package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditMeasurementContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var uiState by mutableStateOf(EditMeasurementUiState())
    private var saves = 0
    private var deletions = 0
    private var closes = 0

    private fun setContent(initial: EditMeasurementUiState = EditMeasurementUiState()) {
        uiState = initial
        composeRule.setContent {
            GymProgressTrackerTheme {
                EditMeasurementContent(
                    uiState = uiState,
                    onInputChange = { type, text -> uiState = uiState.copy(inputs = uiState.inputs + (type to text)) },
                    onSave = { saves++ },
                    onDelete = { deletions++ },
                    onClose = { closes++ }
                )
            }
        }
    }

    private fun str(@StringRes id: Int) = composeRule.activity.getString(id)

    @Test
    fun everyMeasurementCanBeTypedAndSaved() {
        setContent()

        for (type in MeasurementType.entries) {
            composeRule.onNodeWithText(str(type.label)).performScrollTo().performTextInput("42")
        }
        composeRule.onNodeWithText(str(R.string.edit_measurement_save)).performClick()

        composeRule.runOnIdle {
            assertEquals(MeasurementType.entries.associateWith { "42" }, uiState.inputs)
            assertEquals(1, saves)
        }
    }

    @Test
    fun savingNeedsAValue() {
        setContent()
        val save = composeRule.onNodeWithText(str(R.string.edit_measurement_save)).assertIsNotEnabled()
        val weight = composeRule.onNodeWithText(str(R.string.measurement_weight))

        weight.performTextInput("0")
        save.assertIsNotEnabled()

        weight.performTextReplacement("82")
        save.assertIsEnabled()
    }

    @Test
    fun deletingAsksFirst() {
        setContent()
        val delete = composeRule.onNodeWithContentDescription(str(R.string.edit_measurement_delete))

        delete.performClick()
        composeRule.onNodeWithText(str(R.string.delete_measurement_cancel)).performClick()
        assertEquals(0, deletions)

        delete.performClick()
        composeRule.onNodeWithText(str(R.string.delete_measurement_confirm)).performClick()
        assertEquals(1, deletions)
    }

    @Test
    fun leavingWithoutChangesCloses() {
        setContent()

        composeRule.onNodeWithContentDescription(str(R.string.edit_measurement_back)).performClick()

        assertEquals(1, closes)
    }

    @Test
    fun leavingWithChangesAsksFirst() {
        setContent(EditMeasurementUiState(inputs = mapOf(MeasurementType.Weight to "82.5")))

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText(str(R.string.discard_changes_cancel)).performClick()
        assertEquals(0, closes)

        composeRule.onNodeWithContentDescription(str(R.string.edit_measurement_back)).performClick()
        composeRule.onNodeWithText(str(R.string.discard_changes_confirm)).performClick()
        assertEquals(1, closes)
    }
}
