package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.Friends
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FriendsContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bob = Friend(2, "bob", "Bob", "Brown")
    private val carol = Friend(3, "carol", "Carol", "Clark")
    private val dave = Friend(4, "dave", "Dave", "Davis")

    private val clicks = mutableListOf<String>()

    private fun setContent(uiState: FriendsUiState) {
        composeRule.setContent {
            GymProgressTrackerTheme {
                FriendsContent(
                    uiState = uiState,
                    onRetry = { clicks += "retry" },
                    onAddFriend = { clicks += "add" },
                    onAcceptRequest = { clicks += "accept ${it.username}" },
                    onRemoveRequest = { clicks += "remove ${it.username}" },
                    onFriendClick = { clicks += "open ${it.username}" }
                )
            }
        }
    }

    private fun str(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun friendsAndRequestsAreShown() {
        setContent(FriendsUiState(isLoggedIn = true, friends = Friends(listOf(bob), listOf(carol), listOf(dave))))

        for (text in listOf("Bob Brown", "bob", "Carol Clark", str(R.string.friends_incoming_request), "Dave Davis", str(R.string.friends_sent_request))) {
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        composeRule.onNodeWithText(str(R.string.friends_empty)).assertDoesNotExist()
    }

    @Test
    fun requestsCanBeAnsweredAndCancelled() {
        setContent(FriendsUiState(isLoggedIn = true, friends = Friends(listOf(bob), listOf(carol), listOf(dave))))

        composeRule.onNodeWithText(str(R.string.friends_accept)).performClick()
        composeRule.onNodeWithText(str(R.string.friends_decline)).performClick()
        composeRule.onNodeWithText(str(R.string.friends_cancel_request)).performClick()
        composeRule.onNodeWithText(str(R.string.friends_add)).performClick()

        assertEquals(listOf("accept carol", "remove carol", "remove dave", "add"), clicks)
    }

    @Test
    fun onlyFriendsCanBeOpened() {
        setContent(FriendsUiState(isLoggedIn = true, friends = Friends(listOf(bob), listOf(carol), listOf(dave))))

        composeRule.onNodeWithText("Carol Clark").performClick()
        composeRule.onNodeWithText("Dave Davis").performClick()
        composeRule.onNodeWithText("Bob Brown").performClick()

        assertEquals(listOf("open bob"), clicks)
    }

    @Test
    fun requestsCantBeAnsweredDuringAnUpdate() {
        setContent(FriendsUiState(isLoggedIn = true, friends = Friends(incomingRequests = listOf(carol)), isUpdating = true))

        composeRule.onNodeWithText(str(R.string.friends_accept)).assertIsNotEnabled()
        composeRule.onNodeWithText(str(R.string.friends_decline)).assertIsNotEnabled()
    }

    @Test
    fun withoutFriendsItSaysSo() {
        setContent(FriendsUiState(isLoggedIn = true, friends = Friends()))

        composeRule.onNodeWithText(str(R.string.friends_empty)).assertIsDisplayed()
    }

    @Test
    fun loggedOutItAsksToLogInAndHidesTheFriends() {
        setContent(FriendsUiState(isLoggedIn = false, friends = Friends(friends = listOf(bob))))

        composeRule.onNodeWithText(str(R.string.friends_not_logged_in)).assertIsDisplayed()
        composeRule.onNodeWithText("Bob Brown").assertDoesNotExist()
        composeRule.onNodeWithText(str(R.string.friends_add)).assertDoesNotExist()
    }

    @Test
    fun aFailureIsShownAndCanBeTriedAgain() {
        setContent(FriendsUiState(isLoggedIn = true, errorMessage = R.string.friends_error_network))

        composeRule.onNodeWithText(str(R.string.friends_error_network)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.friend_retry)).performClick()
        assertEquals(listOf("retry"), clicks)
        composeRule.onNodeWithText(str(R.string.friends_empty)).assertDoesNotExist()
    }

    @Test
    fun addingAFriendSendsTheTrimmedUsername() {
        val sent = mutableListOf<String>()
        composeRule.setContent {
            GymProgressTrackerTheme {
                AddFriendDialog(uiState = AddFriendUiState(errorMessage = R.string.add_friend_error_unknown_user), onSend = { sent += it }, onDismiss = {})
            }
        }
        composeRule.onNodeWithText(str(R.string.add_friend_error_unknown_user)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.add_friend_confirm)).assertIsNotEnabled()

        composeRule.onNodeWithText(str(R.string.add_friend_username)).performTextInput(" bob ")
        composeRule.onNodeWithText(str(R.string.add_friend_confirm)).performClick()

        assertEquals(listOf("bob"), sent)
    }
}
