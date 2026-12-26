package com.jonatanbengtsson.liftnotes.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.jonatanbengtsson.liftnotes.data.Friend
import com.jonatanbengtsson.liftnotes.data.testId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackStackTest {

    private fun backStack(vararg screens: Screen) = mutableListOf<NavKey>(*screens)

    @Test
    fun `the navigation bar shows on the screens it switches between`() {
        assertTrue(backStack(Screen.StartWorkout).showsNavigationBar)
        assertTrue(backStack(Screen.StartWorkout, Screen.Exercises).showsNavigationBar)
        assertTrue(backStack(Screen.StartWorkout, Screen.Measurements).showsNavigationBar)
        assertTrue(backStack(Screen.StartWorkout, Screen.Friends).showsNavigationBar)
        assertTrue(backStack(Screen.StartWorkout, Screen.User).showsNavigationBar)
    }

    @Test
    fun `the navigation bar hides during a workout, on a completed workout, on an exercise's history, on a measurement, on a friend and on the login`() {
        assertFalse(backStack(Screen.StartWorkout, Screen.Workout).showsNavigationBar)
        assertFalse(backStack(Screen.StartWorkout, Screen.WorkoutDetails(testId(20))).showsNavigationBar)
        assertFalse(backStack(Screen.StartWorkout, Screen.Exercises, Screen.ExerciseHistory(testId(1))).showsNavigationBar)
        assertFalse(backStack(Screen.StartWorkout, Screen.Measurements, Screen.EditMeasurement(testId(1))).showsNavigationBar)
        assertFalse(backStack(Screen.StartWorkout, Screen.Friends, Screen.FriendProfile(Friend(2, "bob", "Bob", "Brown"))).showsNavigationBar)
        assertFalse(backStack(Screen.StartWorkout, Screen.User, Screen.Login).showsNavigationBar)
        assertFalse(backStack(Screen.Login).showsNavigationBar)
    }

    @Test
    fun `navigating opens the screen on top`() {
        val backStack = backStack(Screen.StartWorkout)

        backStack.navigateTo(Screen.Workout)

        assertEquals(backStack(Screen.StartWorkout, Screen.Workout), backStack)
    }

    @Test
    fun `navigating to the screen already on top is ignored`() {
        val backStack = backStack(Screen.StartWorkout, Screen.Workout)

        backStack.navigateTo(Screen.Workout)

        assertEquals(backStack(Screen.StartWorkout, Screen.Workout), backStack)
    }

    @Test
    fun `a screen that isn't open is opened on top`() {
        val workout = Screen.WorkoutDetails(testId(20))
        val edit = Screen.EditWorkout(testId(20))
        val backStack = backStack(Screen.StartWorkout, workout)

        backStack.returnToOrOpen(edit)

        assertEquals(backStack(Screen.StartWorkout, workout, edit), backStack)
    }

    @Test
    fun `editing a workout that's already being edited returns to it`() {
        val workout = Screen.WorkoutDetails(testId(20))
        val edit = Screen.EditWorkout(testId(20))
        val backStack = backStack(Screen.StartWorkout, workout, edit, Screen.ExerciseHistory(testId(1)), workout)

        backStack.returnToOrOpen(edit)

        assertEquals(backStack(Screen.StartWorkout, workout, edit), backStack)
    }

    @Test
    fun `closing a screen that's open twice returns to the one below it`() {
        val workout = Screen.WorkoutDetails(testId(20))
        val exercise = Screen.ExerciseHistory(testId(1))
        val backStack = backStack(Screen.StartWorkout, workout, exercise, workout)

        backStack.close(workout)

        assertEquals(backStack(Screen.StartWorkout, workout, exercise), backStack)
    }

    @Test
    fun `closing a screen that isn't open is ignored`() {
        val backStack = backStack(Screen.StartWorkout)

        backStack.close(Screen.Login)

        assertEquals(backStack(Screen.StartWorkout), backStack)
    }

    @Test
    fun `the user tab opens over the start screen, so back returns to it`() {
        val backStack = backStack(Screen.StartWorkout)

        backStack.selectTab(Screen.User)

        assertEquals(backStack(Screen.StartWorkout, Screen.User), backStack)
    }

    @Test
    fun `switching between the other tabs keeps only the start screen below`() {
        val backStack = backStack(Screen.StartWorkout, Screen.User)

        backStack.selectTab(Screen.Exercises)

        assertEquals(backStack(Screen.StartWorkout, Screen.Exercises), backStack)
    }

    @Test
    fun `the workout tab returns to the start screen`() {
        val backStack = backStack(Screen.StartWorkout, Screen.User)

        backStack.selectTab(Screen.StartWorkout)

        assertEquals(backStack(Screen.StartWorkout), backStack)
    }

    @Test
    fun `selecting the tab already shown is ignored`() {
        val backStack = backStack(Screen.StartWorkout, Screen.User)

        backStack.selectTab(Screen.User)

        assertEquals(backStack(Screen.StartWorkout, Screen.User), backStack)
    }
}
