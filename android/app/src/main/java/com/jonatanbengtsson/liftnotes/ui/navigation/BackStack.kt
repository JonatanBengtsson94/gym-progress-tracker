package com.jonatanbengtsson.liftnotes.ui.navigation

import androidx.navigation3.runtime.NavKey

private val TABS = listOf(Screen.StartWorkout, Screen.Exercises, Screen.Measurements, Screen.Friends, Screen.User)

/** True when the screen on top is one the navigation bar switches between. */
internal val List<NavKey>.showsNavigationBar: Boolean
    get() = lastOrNull() in TABS

/** Opens [screen] on top. Ignored if it's already on top, as when a second tap lands while it animates in. */
internal fun MutableList<NavKey>.navigateTo(screen: Screen) {
    if (lastOrNull() != screen) add(screen)
}

/**
 * Goes back to [screen] if it's already open, closing those above it, and otherwise opens it on top. A screen
 * that's open twice shares its view model, so one that closes once it has saved would close again right away.
 */
internal fun MutableList<NavKey>.returnToOrOpen(screen: Screen) {
    val index = lastIndexOf(screen)
    if (index == -1) add(screen) else while (lastIndex > index) removeAt(lastIndex)
}

/**
 * Closes [screen]. It can be open more than once, as a workout leads to its exercises and those to their
 * workouts, and then only the one opened last is closed.
 */
internal fun MutableList<NavKey>.close(screen: Screen) {
    val index = lastIndexOf(screen)
    if (index != -1) removeAt(index)
}

/**
 * Switches to the navigation bar's [screen]. The start screen stays at the bottom of the back stack,
 * so back from any other tab returns to it.
 */
internal fun MutableList<NavKey>.selectTab(screen: Screen) {
    if (lastOrNull() == screen) return
    while (size > 1) removeAt(lastIndex)
    if (screen != Screen.StartWorkout) add(screen)
}
