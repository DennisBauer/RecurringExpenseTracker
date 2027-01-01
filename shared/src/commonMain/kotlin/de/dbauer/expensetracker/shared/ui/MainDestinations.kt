package de.dbauer.expensetracker.shared.ui

import de.dbauer.expensetracker.shared.data.BottomNavigation
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.UpcomingPane
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.bottom_nav_home
import recurringexpensetracker.shared.generated.resources.bottom_nav_settings
import recurringexpensetracker.shared.generated.resources.bottom_nav_upcoming
import recurringexpensetracker.shared.generated.resources.ic_credit_card
import recurringexpensetracker.shared.generated.resources.ic_home
import recurringexpensetracker.shared.generated.resources.ic_settings

/** Shown in the bottom bar or in the side rail. */
internal val mainDestinations =
    listOf(
        BottomNavigation(HomePane(), Res.string.bottom_nav_home, Res.drawable.ic_home),
        BottomNavigation(UpcomingPane, Res.string.bottom_nav_upcoming, Res.drawable.ic_credit_card),
        BottomNavigation(SettingsPane, Res.string.bottom_nav_settings, Res.drawable.ic_settings),
    )
