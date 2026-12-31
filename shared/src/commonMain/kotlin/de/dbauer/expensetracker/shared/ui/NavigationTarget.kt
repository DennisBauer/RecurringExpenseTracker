package de.dbauer.expensetracker.shared.ui

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.data.EmptyPane
import de.dbauer.expensetracker.shared.data.ExpenseDetailsPane
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.SettingsPaneAbout
import de.dbauer.expensetracker.shared.data.SettingsPaneDefaultCurrency
import de.dbauer.expensetracker.shared.data.SettingsPaneLibraries
import de.dbauer.expensetracker.shared.data.SettingsPaneSync
import de.dbauer.expensetracker.shared.data.TagsPane
import de.dbauer.expensetracker.shared.data.UpcomingPane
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

/** Closes an open form without asking. */
internal fun navigateTo(
    target: NavigationTarget,
    mainNavController: NavController,
    contentNavController: NavController,
) {
    when (target) {
        NavigationTarget.Home -> {
            contentNavController.closePages()
            mainNavController.switchTo(HomePane())
        }

        NavigationTarget.Upcoming -> {
            contentNavController.closePages()
            mainNavController.switchTo(UpcomingPane)
        }

        NavigationTarget.Settings -> {
            contentNavController.closePages()
            mainNavController.switchTo(SettingsPane)
        }

        NavigationTarget.NewExpense -> {
            contentNavController.openForm(EditExpensePane())
        }

        is NavigationTarget.ExpenseDetails -> {
            contentNavController.openPage(ExpenseDetailsPane(target.expenseId))
        }

        is NavigationTarget.EditExpense -> {
            contentNavController.openForm(EditExpensePane(expenseId = target.expenseId))
        }

        is NavigationTarget.DuplicateExpense -> {
            contentNavController.openForm(EditExpensePane(duplicateFromId = target.expenseId))
        }

        NavigationTarget.Tags -> {
            contentNavController.openPage(TagsPane)
        }

        NavigationTarget.DefaultCurrency -> {
            contentNavController.openPage(SettingsPaneDefaultCurrency)
        }

        NavigationTarget.Sync -> {
            mainNavController.switchTo(SettingsPane)
            contentNavController.openPage(SettingsPaneSync)
        }

        NavigationTarget.About -> {
            contentNavController.openPage(SettingsPaneAbout)
        }
    }
}

/** Shows a page of the content pane instead of the open one. If it is already open, only pages on top of it are closed. */
internal inline fun <reified T : Any> NavController.openPage(route: T) {
    val isOpen = runCatching { getBackStackEntry(route) }.isSuccess
    // The tags can also be open on top of a form, which has to be closed.
    val belongsToForm = route is TagsPane && findEditEntry() != null
    if (isOpen && !belongsToForm) {
        popBackStack(route, inclusive = false)
    } else {
        navigate(route) { popUpTo<EmptyPane>() }
    }
}

/** Opens a form on top of the open page. It replaces an open one, whose input is lost. */
internal fun NavController.openForm(route: EditExpensePane) {
    val openForm = findEditEntry()?.toRoute<EditExpensePane>()
    val isSameForm = openForm?.expenseId == route.expenseId && openForm?.duplicateFromId == route.duplicateFromId
    if (openForm != null && isSameForm && !hasUnsavedInput()) {
        // Only the tags can be open on top of it.
        popBackStack<EditExpensePane>(inclusive = false)
    } else {
        navigate(route) {
            if (openForm != null) popUpTo<EditExpensePane> { inclusive = true }
        }
    }
}

/**
 * Closes the form after saving.
 *
 * @param showDetails if the saved expense should be shown, otherwise it returns to the previous page
 */
internal fun NavController.closeSavedForm(
    expenseId: Int,
    showDetails: Boolean,
) {
    popBackStack<EditExpensePane>(inclusive = true)
    if (showDetails) openPage(ExpenseDetailsPane(expenseId))
}

/** Closes the form of a deleted expense, and its details below. */
internal fun NavController.closeFormOfDeletedExpense(expenseId: Int) {
    if (findEditEntry()?.toRoute<EditExpensePane>()?.expenseId != expenseId) return
    popBackStack<EditExpensePane>(inclusive = true)
    popBackStack(ExpenseDetailsPane(expenseId), inclusive = true)
}

/**
 * What the content pane shows, to mark it in the main pane. Null for a new or duplicated expense, because it isn't in
 * the lists yet, also if another page is open below the form.
 */
internal fun NavController.findOpenTarget(): NavigationTarget? {
    // First, because the tags can be open on top of it.
    findEditEntry()?.let { form ->
        return form.toRoute<EditExpensePane>().expenseId?.let { NavigationTarget.ExpenseDetails(it) }
    }
    val entry = currentBackStackEntry ?: return null
    return with(entry.destination) {
        when {
            hasRoute<ExpenseDetailsPane>() -> {
                NavigationTarget.ExpenseDetails(entry.toRoute<ExpenseDetailsPane>().expenseId)
            }

            hasRoute<TagsPane>() -> {
                NavigationTarget.Tags
            }

            hasRoute<SettingsPaneDefaultCurrency>() -> {
                NavigationTarget.DefaultCurrency
            }

            hasRoute<SettingsPaneSync>() -> {
                NavigationTarget.Sync
            }

            hasRoute<SettingsPaneAbout>() || hasRoute<SettingsPaneLibraries>() -> {
                NavigationTarget.About
            }

            else -> {
                null
            }
        }
    }
}
