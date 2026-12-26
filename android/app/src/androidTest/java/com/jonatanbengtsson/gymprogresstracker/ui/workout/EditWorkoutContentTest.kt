package com.jonatanbengtsson.gymprogresstracker.ui.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.SetEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExerciseEntry
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class EditWorkoutContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entries =
        listOf(WorkoutExerciseEntry(Exercise(testId(1), "Bench Press"), listOf(SetEntry(weightKg = "60", reps = "8"))))
    private val unchanged = EditWorkoutUiState(name = "Push Day", workoutExercises = entries, savedExercises = entries)

    private var saves = 0
    private var closes = 0
    private val startTimes = mutableListOf<LocalTime>()
    private val endTimes = mutableListOf<LocalTime>()
    private val exerciseEvents = mutableListOf<String>()

    private fun setContent(uiState: EditWorkoutUiState) {
        composeRule.setContent {
            GymProgressTrackerTheme {
                EditWorkoutContent(
                    uiState = uiState,
                    onStartTimeChange = { startTimes += it },
                    onEndTimeChange = { endTimes += it },
                    onExerciseSelected = {},
                    onCreateExercise = {},
                    onRenameExercise = { id, name -> exerciseEvents += "rename $id $name" },
                    onDeleteExercise = { exerciseEvents += "delete $it" },
                    onRemoveExercise = { exerciseEvents += "remove $it" },
                    onAddSet = {},
                    onRemoveSet = { _, _ -> },
                    onWeightChange = { _, _, _ -> },
                    onRepsChange = { _, _, _ -> },
                    onSave = { saves++ },
                    onClose = { closes++ },
                    onExerciseClick = {}
                )
            }
        }
    }

    private fun clickBack() =
        composeRule.onNodeWithContentDescription(context.getString(R.string.edit_workout_back)).performClick()

    @Test
    fun theSetsAreShownWithoutCompletingThem() {
        setContent(unchanged)

        for (text in listOf("Push Day", "Bench Press", "60", "8")) composeRule.onNodeWithText(text).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_complete_set, 1)).assertDoesNotExist()
    }

    @Test
    fun removingAnExerciseWithSetsAsksFirst() {
        setContent(unchanged)

        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_remove_exercise, "Bench Press")).performClick()
        composeRule.onNodeWithText(context.getString(R.string.workout_remove_exercise_title, "Bench Press")).assertIsDisplayed()
        assertEquals(emptyList<String>(), exerciseEvents)
        composeRule.onNodeWithText(context.getString(R.string.workout_remove_exercise_confirm)).performClick()

        assertEquals(listOf("remove ${testId(1)}"), exerciseEvents)
    }

    @Test
    fun theUsersOwnExercisesCanBeDeletedWhilePickingOne() {
        val dips = Exercise(testId(2), "Dips")
        setContent(unchanged.copy(exercises = listOf(entries.single().exercise, dips), ownExerciseIds = setOf(dips.id)))

        composeRule.onNodeWithText(context.getString(R.string.workout_add_exercise)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.exercise_menu, "Bench Press")).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.exercise_menu, "Dips")).performClick()
        composeRule.onNodeWithText(context.getString(R.string.exercise_menu_delete)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.delete_exercise_confirm)).performClick()

        assertEquals(listOf("delete ${dips.id}"), exerciseEvents)
    }

    @Test
    fun theEndTimeCanBePicked() {
        val end = LocalDateTime.of(2026, 9, 30, 20, 5)
        val zone = ZoneId.systemDefault()
        setContent(
            unchanged.copy(startedAt = end.minusHours(3).atZone(zone).toInstant(), completedAt = end.atZone(zone).toInstant())
        )
        composeRule.onNodeWithText(context.getString(R.string.edit_workout_duration, "3:00:00")).assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.edit_workout_end)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.pick_time_confirm)).performClick()

        assertEquals(listOf(LocalTime.of(20, 5)), endTimes)
        assertEquals(emptyList<LocalTime>(), startTimes)
    }

    @Test
    fun saveSaves() {
        setContent(unchanged)

        composeRule.onNodeWithText(context.getString(R.string.edit_workout_save)).performClick()

        assertEquals(1, saves)
    }

    @Test
    fun backClosesAtOnceWithoutChanges() {
        setContent(unchanged)

        clickBack()

        assertEquals(1, closes)
    }

    @Test
    fun backAsksBeforeDiscardingChanges() {
        setContent(unchanged.copy(savedExercises = emptyList()))

        clickBack()
        composeRule.onNodeWithText(context.getString(R.string.discard_changes_cancel)).performClick()
        assertEquals(0, closes)

        clickBack()
        composeRule.onNodeWithText(context.getString(R.string.discard_changes_confirm)).performClick()
        assertEquals(1, closes)
    }
}
