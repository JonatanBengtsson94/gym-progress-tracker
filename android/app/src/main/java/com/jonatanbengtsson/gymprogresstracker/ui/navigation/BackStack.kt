package com.jonatanbengtsson.gymprogresstracker.ui.navigation

import androidx.navigation3.runtime.NavKey

private val TABS =
    listOf(Screen.StartWorkout, Screen.History, Screen.Exercises, Screen.Measurements, Screen.Friends, Screen.User)

/** True when the screen on top is one the navigation bar switches between. */
internal val List<NavKey>.showsNavigationBar: Boolean
    get() = lastOrNull() in TABS

/** Opens [screen] on top. Ignored if it's already on top, as when a second tap lands while it animates in. */
internal fun MutableList<NavKey>.navigateTo(screen: Screen) {
    if (lastOrNull() != screen) add(screen)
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
