package de.dbauer.expensetracker.shared.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.viewmodel.EditRecurringExpenseViewModel

/** The edit screen, also if the tags are open on top of it. */
internal fun NavController.findEditEntry(): NavBackStackEntry? =
    runCatching { getBackStackEntry<EditExpensePane>() }.getOrNull()

internal fun NavController.hasUnsavedInput(): Boolean {
    val entry = findEditEntry() ?: return false
    // Without a factory, because there is no input either if the view model doesn't exist yet.
    val provider = ViewModelProvider.create(entry, viewModelFactory { })
    return runCatching { provider[EditRecurringExpenseViewModel::class] }.getOrNull()?.hasUnsavedChanges == true
}
