package com.jonatanbengtsson.liftnotes.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.Exercise
import com.jonatanbengtsson.liftnotes.data.testId
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExercisesContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val benchPress = Exercise(testId(1), "Bench Press (Barbell)")
    private val squat = Exercise(testId(2), "Squat (Barbell)")

    private val events = mutableListOf<String>()

    private fun setContent(uiState: ExercisesUiState) {
        var state by mutableStateOf(uiState)
        composeRule.setContent {
            LiftnotesTheme {
                ExercisesContent(
                    uiState = state,
                    onExerciseClick = { events += "open $it" },
                    onCreateExercise = { name ->
                        events += "create $name"
                        state = state.copy(exercises = (state.exercises.orEmpty() + Exercise(testId(1000), name)).sortedBy { it.name })
                    },
                    onRenameExercise = { id, name -> events += "rename $id $name" },
                    onDeleteExercise = { events += "delete $it" }
                )
            }
        }
    }

    private fun str(@StringRes id: Int, vararg formatArgs: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *formatArgs)

    @Test
    fun anExerciseCanBeSearchedForAndOpened() {
        setContent(ExercisesUiState(listOf(benchPress, squat)))

        composeRule.onNode(hasSetTextAction()).performTextInput("bench")
        composeRule.onNodeWithText(squat.name).assertDoesNotExist()
        composeRule.onNodeWithText(benchPress.name).performClick()

        assertEquals(listOf("open ${benchPress.id}"), events)
    }

    @Test
    fun aCreatedExerciseIsScrolledTo() {
        setContent(ExercisesUiState((1..100).map { Exercise(testId(it), "Exercise %03d".format(it)) }))

        composeRule.onNodeWithText(str(R.string.workout_create_exercise)).performClick()
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Zercher Squat")
        composeRule.onNode(hasText(str(R.string.exercises_create_confirm)) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(listOf("create Zercher Squat"), events)
        // The keyboard covers the end of the list until it has closed.
        composeRule.waitUntil(timeoutMillis = 5_000) { composeRule.onNodeWithText("Zercher Squat").isDisplayed() }
    }

    @Test
    fun onlyTheUsersOwnExercisesHaveAMenu() {
        setContent(ExercisesUiState(listOf(benchPress, squat), ownExerciseIds = setOf(squat.id)))

        composeRule.onNodeWithContentDescription(str(R.string.exercise_menu, benchPress.name)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(str(R.string.exercise_menu, squat.name)).performClick()
        composeRule.onNodeWithText(str(R.string.exercise_menu_delete)).performClick()
        composeRule.onNode(hasText(str(R.string.delete_exercise_confirm)) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(listOf("delete ${squat.id}"), events)
    }

    @Test
    fun nothingIsSaidUntilTheExercisesHaveBeenRead() {
        setContent(ExercisesUiState(exercises = null))

        composeRule.onNodeWithText(str(R.string.workout_no_exercises)).assertDoesNotExist()
    }
}
