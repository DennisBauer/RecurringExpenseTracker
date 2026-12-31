package de.dbauer.expensetracker.shared.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.Settings
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import de.dbauer.expensetracker.shared.data.BottomNavigation
import de.dbauer.expensetracker.shared.data.EmptyPane
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.UpcomingPane
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.bottom_nav_home
import recurringexpensetracker.shared.generated.resources.bottom_nav_settings
import recurringexpensetracker.shared.generated.resources.bottom_nav_upcoming

/** Shown in the bottom bar or in the side rail. */
internal val mainDestinations =
    listOf(
        BottomNavigation(HomePane(), Res.string.bottom_nav_home, Icons.Rounded.Home),
        BottomNavigation(UpcomingPane, Res.string.bottom_nav_upcoming, Icons.Rounded.Payment),
        BottomNavigation(SettingsPane, Res.string.bottom_nav_settings, Icons.Rounded.Settings),
    )

/** The destination that is open, also if another page like the details is open on top of it. */
internal fun NavController.findMainDestination(): BottomNavigation? {
    val startDestination = graph.findStartDestination()
    return findMainDestination(
        isStart = { startDestination.hasRoute(it.route::class) },
        isOnBackStack = { destination ->
            // There is no other public way to look below the top of the back stack.
            runCatching { getBackStackEntry(destination.route::class) }.isSuccess
        },
    )
}

/** The start destination always stays at the bottom of the back stack, and at most one other is above it. */
internal fun findMainDestination(
    isStart: (BottomNavigation) -> Boolean,
    isOnBackStack: (BottomNavigation) -> Boolean,
): BottomNavigation? {
    val (start, others) = mainDestinations.partition(isStart)
    return others.firstOrNull(isOnBackStack) ?: start.firstOrNull()
}

/** Closes all pages of the content pane, so that only the main pane is left. */
internal fun NavController.closePages() {
    popBackStack<EmptyPane>(inclusive = false, saveState = false)
}

/** Unlike navigateUp it does nothing on the start page, for example after tapping the back arrow twice. */
internal fun NavController.closePage() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Every destination keeps its state, for example the scroll position. */
internal fun NavController.switchTo(route: MainNavRoute) {
    if (findMainDestination()?.route?.let { it::class } == route::class) return
    navigate(route) {
        // Avoids a large back stack when switching often.
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
