package de.dbauer.expensetracker.shared.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.Settings
import de.dbauer.expensetracker.shared.data.BottomNavigation
import de.dbauer.expensetracker.shared.data.HomePane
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
