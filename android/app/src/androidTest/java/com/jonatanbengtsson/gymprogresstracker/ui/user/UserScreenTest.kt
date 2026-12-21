package com.jonatanbengtsson.gymprogresstracker.ui.user

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.AutoSyncState
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.SessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises UserScreen wired to a real UserViewModel, with the session and syncing faked. */
@RunWith(AndroidJUnit4::class)
class UserScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeSessionRepository(session: SessionState) : SessionRepository {
        override val session = MutableStateFlow(session)

        override suspend fun logIn(username: String, sessionId: String) {
            session.value = SessionState.LoggedIn(sessionId, username)
        }

        override suspend fun endSession(sessionId: String) = error("Not used on the user screen")
    }

    private lateinit var sessionRepository: FakeSessionRepository
    private val syncState = MutableStateFlow(AutoSyncState())
    private var logInCalls = 0

    private fun setContent(session: SessionState) {
        sessionRepository = FakeSessionRepository(session)
        // On the main thread, like viewModel() would, since it updates its state as it starts.
        val viewModel = composeRule.runOnUiThread {
            UserViewModel(sessionRepository, MutableStateFlow(emptyList<CompletedWorkout>()), MutableStateFlow(1), syncState)
        }
        composeRule.setContent {
            GymProgressTrackerTheme {
                UserScreen(onLogIn = { logInCalls++ }, onWorkoutClick = {}, viewModel = viewModel)
            }
        }
    }

    private fun str(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun withoutASessionTheButtonOpensTheLogin() {
        setContent(SessionState.LoggedOut("alice"))

        composeRule.onNodeWithText(str(R.string.user_log_in_to_sync)).performClick()

        assertEquals(1, logInCalls)
    }

    @Test
    fun loggingInHidesTheButton() {
        setContent(SessionState.LoggedOut("alice"))

        composeRule.runOnIdle { sessionRepository.session.value = SessionState.LoggedIn("session-123", "alice") }

        composeRule.onNodeWithText(str(R.string.user_logged_in_as)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.user_log_in_to_sync)).assertDoesNotExist()
    }

    @Test
    fun showsASyncInProgress() {
        setContent(SessionState.LoggedIn("session-123", "alice"))

        composeRule.runOnIdle { syncState.value = AutoSyncState(isSyncing = true) }

        composeRule.onNodeWithText(str(R.string.user_syncing)).assertIsDisplayed()
    }
}
