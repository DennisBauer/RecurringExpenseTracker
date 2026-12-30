package de.dbauer.expensetracker.shared.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.toRoute
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.viewmodel.EditRecurringExpenseViewModel

/** What was tapped while an expense is edited. */
internal enum class LeaveEditTarget { Home, Upcoming, Settings, NewExpense }

/** The edit screen, also if the tags are open on top of it. */
internal fun NavController.findEditEntry(): NavBackStackEntry? =
    runCatching { getBackStackEntry<EditExpensePane>() }.getOrNull()

internal fun NavController.hasUnsavedInput(): Boolean {
    val entry = findEditEntry() ?: return false
    // Without a factory, because there is no input either if the view model doesn't exist yet.
    val provider = ViewModelProvider.create(entry, viewModelFactory { })
    return runCatching { provider[EditRecurringExpenseViewModel::class] }.getOrNull()?.hasUnsavedChanges == true
}

/** Opens an empty form. It replaces an open one, whose input is lost. */
internal fun NavController.openNewExpense() {
    val editPane = findEditEntry()?.toRoute<EditExpensePane>()
    val isNewExpenseOpen = editPane != null && editPane.expenseId == null && editPane.duplicateFromId == null
    if (isNewExpenseOpen && !hasUnsavedInput()) {
        // Only the tags can be open on top of it.
        popBackStack<EditExpensePane>(inclusive = false)
    } else {
        navigate(EditExpensePane()) {
            if (editPane != null) popUpTo<EditExpensePane> { inclusive = true }
        }
    }
}
