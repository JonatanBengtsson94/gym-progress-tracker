package com.jonatanbengtsson.gymprogresstracker.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.ui.exercises.ExercisesScreen
import com.jonatanbengtsson.gymprogresstracker.ui.friends.FriendProfileScreen
import com.jonatanbengtsson.gymprogresstracker.ui.friends.FriendWorkoutsLoader
import com.jonatanbengtsson.gymprogresstracker.ui.friends.FriendsScreen
import com.jonatanbengtsson.gymprogresstracker.ui.history.ExerciseHistoryScreen
import com.jonatanbengtsson.gymprogresstracker.ui.history.HistoryScreen
import com.jonatanbengtsson.gymprogresstracker.ui.history.WorkoutDetailsScreen
import com.jonatanbengtsson.gymprogresstracker.ui.login.LoginScreen
import com.jonatanbengtsson.gymprogresstracker.ui.measurements.EditMeasurementScreen
import com.jonatanbengtsson.gymprogresstracker.ui.measurements.EditMeasurementViewModel
import com.jonatanbengtsson.gymprogresstracker.ui.measurements.MeasurementsScreen
import com.jonatanbengtsson.gymprogresstracker.ui.start.StartWorkoutScreen
import com.jonatanbengtsson.gymprogresstracker.ui.user.UserScreen
import com.jonatanbengtsson.gymprogresstracker.ui.workout.EditWorkoutScreen
import com.jonatanbengtsson.gymprogresstracker.ui.workout.WorkoutScreen
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

/** The screens of the app. */
sealed interface Screen : NavKey {
    @Serializable
    data object StartWorkout : Screen

    @Serializable
    data object Workout : Screen

    @Serializable
    data object History : Screen

    /**
     * The completed workout [workoutId] of the friend [friendId], or the user's own if it's null, opened
     * from [History], [User] and [FriendProfile].
     */
    @Serializable
    data class WorkoutDetails(val workoutId: Uuid, val friendId: Int? = null) : Screen

    /** Editing the user's completed workout [workoutId], opened from [WorkoutDetails]. */
    @Serializable
    data class EditWorkout(val workoutId: Uuid) : Screen

    @Serializable
    data object Exercises : Screen

    /**
     * Every completed set of the exercise [exerciseId] by the friend [friendId], or the user if it's null,
     * opened from [Exercises], [WorkoutDetails], [EditWorkout] and [Workout].
     */
    @Serializable
    data class ExerciseHistory(val exerciseId: Uuid, val friendId: Int? = null) : Screen

    @Serializable
    data object Measurements : Screen

    /** Editing the user's measurement [measurementId], opened from [Measurements]. */
    @Serializable
    data class EditMeasurement(val measurementId: Uuid) : Screen

    @Serializable
    data object Friends : Screen

    @Serializable
    data object User : Screen

    /** The workouts of [friend], opened from [Friends]. */
    @Serializable
    data class FriendProfile(val friend: Friend) : Screen

    @Serializable
    data object Login : Screen
}

/**
 * Navigates between the app's screens, starting at [Screen.StartWorkout]. A navigation bar switches
 * between the start screen, [Screen.History], [Screen.Exercises], [Screen.Measurements], [Screen.Friends] and
 * [Screen.User], and is hidden on the other screens.
 * [Screen.Login] opens over the screen that needs a session and closes once the user has logged in. Each screen gets its own
 * view models, cleared when the screen is popped or this leaves the composition. Only the measurement being logged on
 * [Screen.Measurements] is kept after that.
 */
@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val backStack = rememberNavBackStack(Screen.StartWorkout)
    val currentScreen = backStack.last()
    val viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (backStack.showsNavigationBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentScreen == Screen.StartWorkout,
                        onClick = { backStack.selectTab(Screen.StartWorkout) },
                        icon = { Icon(painterResource(R.drawable.ic_fitness_center), contentDescription = null) },
                        label = { TabLabel(R.string.navigation_workout) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == Screen.History,
                        onClick = { backStack.selectTab(Screen.History) },
                        icon = { Icon(painterResource(R.drawable.ic_history), contentDescription = null) },
                        label = { TabLabel(R.string.navigation_history) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == Screen.Exercises,
                        onClick = { backStack.selectTab(Screen.Exercises) },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                        label = { TabLabel(R.string.navigation_exercises) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == Screen.Measurements,
                        onClick = { backStack.selectTab(Screen.Measurements) },
                        icon = { Icon(painterResource(R.drawable.ic_ruler), contentDescription = null) },
                        label = { TabLabel(R.string.navigation_measurements) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == Screen.Friends,
                        onClick = { backStack.selectTab(Screen.Friends) },
                        icon = { Icon(painterResource(R.drawable.ic_group), contentDescription = null) },
                        label = { TabLabel(R.string.navigation_friends) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == Screen.User,
                        onClick = { backStack.selectTab(Screen.User) },
                        icon = { Icon(Icons.Filled.Person, contentDescription = null) },
                        label = { TabLabel(R.string.navigation_user) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavDisplay(
            backStack = backStack,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            entryProvider = entryProvider {
                entry<Screen.StartWorkout> {
                    StartWorkoutScreen(
                        onStartNewWorkout = { backStack.navigateTo(Screen.Workout) },
                        onContinueWorkout = { backStack.navigateTo(Screen.Workout) },
                        onStartFromTemplate = { backStack.navigateTo(Screen.Workout) }
                    )
                }
                entry<Screen.Workout> {
                    WorkoutScreen(
                        onWorkoutSaved = { backStack.remove(Screen.Workout) },
                        onWorkoutDiscarded = { backStack.remove(Screen.Workout) },
                        onExerciseClick = { backStack.navigateTo(Screen.ExerciseHistory(it)) }
                    )
                }
                entry<Screen.History> {
                    HistoryScreen(onWorkoutClick = { backStack.navigateTo(Screen.WorkoutDetails(it)) })
                }
                entry<Screen.WorkoutDetails> { screen ->
                    FriendWorkoutsLoader(friendId = screen.friendId, onBack = { backStack.remove(screen) }) {
                        WorkoutDetailsScreen(
                            workoutId = screen.workoutId,
                            friendId = screen.friendId,
                            onBack = { backStack.remove(screen) },
                            onEdit = { backStack.navigateTo(Screen.EditWorkout(screen.workoutId)) },
                            onExerciseClick = { backStack.navigateTo(Screen.ExerciseHistory(it, screen.friendId)) }
                        )
                    }
                }
                entry<Screen.EditWorkout> { screen ->
                    EditWorkoutScreen(
                        workoutId = screen.workoutId,
                        onClose = { backStack.remove(screen) },
                        onExerciseClick = { backStack.navigateTo(Screen.ExerciseHistory(it)) }
                    )
                }
                entry<Screen.Exercises> {
                    ExercisesScreen(onExerciseClick = { backStack.navigateTo(Screen.ExerciseHistory(it)) })
                }
                entry<Screen.ExerciseHistory> { screen ->
                    FriendWorkoutsLoader(friendId = screen.friendId, onBack = { backStack.remove(screen) }) {
                        ExerciseHistoryScreen(
                            exerciseId = screen.exerciseId,
                            friendId = screen.friendId,
                            onBack = { backStack.remove(screen) }
                        )
                    }
                }
                entry<Screen.Measurements> {
                    MeasurementsScreen(
                        onMeasurementClick = { backStack.navigateTo(Screen.EditMeasurement(it)) },
                        // Outlives the screen, so what has been typed is still there after switching tabs.
                        newMeasurementViewModel = viewModel(viewModelStoreOwner, factory = EditMeasurementViewModel.factory(null))
                    )
                }
                entry<Screen.EditMeasurement> { screen ->
                    EditMeasurementScreen(measurementId = screen.measurementId, onClose = { backStack.remove(screen) })
                }
                entry<Screen.User> {
                    UserScreen(
                        onLogIn = { backStack.navigateTo(Screen.Login) },
                        onWorkoutClick = { backStack.navigateTo(Screen.WorkoutDetails(it)) }
                    )
                }
                entry<Screen.Friends> {
                    FriendsScreen(onFriendClick = { backStack.navigateTo(Screen.FriendProfile(it)) })
                }
                entry<Screen.FriendProfile> { screen ->
                    FriendProfileScreen(
                        friend = screen.friend,
                        onBack = { backStack.remove(screen) },
                        onWorkoutClick = { backStack.navigateTo(Screen.WorkoutDetails(it, screen.friend.userId)) }
                    )
                }
                entry<Screen.Login> {
                    LoginScreen(onLoggedIn = { backStack.remove(Screen.Login) })
                }
            }
        )
    }
}

/** A tab's name on one line, in smaller text if it doesn't fit otherwise. */
@Composable
private fun TabLabel(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = LocalTextStyle.current.fontSize)
    )
}
