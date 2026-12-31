package de.dbauer.expensetracker.shared.ui

import kotlinx.serialization.Serializable

/** Where a tap outside of an open form leads to. Has to wait if the input of the form isn't saved. */
@Serializable
internal sealed interface NavigationTarget {
    @Serializable
    data object Home : NavigationTarget

    @Serializable
    data object Upcoming : NavigationTarget

    @Serializable
    data object Settings : NavigationTarget

    @Serializable
    data object NewExpense : NavigationTarget

    @Serializable
    data class ExpenseDetails(val expenseId: Int) : NavigationTarget

    @Serializable
    data class EditExpense(val expenseId: Int) : NavigationTarget

    @Serializable
    data class DuplicateExpense(val expenseId: Int) : NavigationTarget

    @Serializable
    data object Tags : NavigationTarget

    @Serializable
    data object DefaultCurrency : NavigationTarget

    /** Can also be opened from the lists, if there is a problem. */
    @Serializable
    data object Sync : NavigationTarget

    @Serializable
    data object About : NavigationTarget
}
