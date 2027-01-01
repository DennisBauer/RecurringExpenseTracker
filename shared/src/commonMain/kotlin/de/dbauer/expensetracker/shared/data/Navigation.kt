package de.dbauer.expensetracker.shared.data

import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

data class BottomNavigation(
    val route: MainNavRoute,
    val name: StringResource,
    val icon: DrawableResource,
)

@Serializable
sealed interface MainNavRoute

@Serializable
data class HomePane(val showArchived: Boolean = false) : MainNavRoute

@Serializable
data object UpcomingPane : MainNavRoute

@Serializable
data object SettingsPane : MainNavRoute

/** Opened from the lists or the settings, beside or on top of them. */
@Serializable
sealed interface PageRoute

/** Opened from the settings. */
@Serializable
sealed interface SettingsPageRoute : PageRoute

@Serializable
data object SettingsPaneAbout : SettingsPageRoute

@Serializable
data object SettingsPaneLibraries : SettingsPageRoute

@Serializable
data object SettingsPaneDefaultCurrency : SettingsPageRoute

@Serializable
data object SettingsPaneSync : SettingsPageRoute

@Serializable
data class ExpenseDetailsPane(val expenseId: Int) : PageRoute

/** @property duplicateFromId the expense a new one is prefilled with, if [expenseId] is null */
@Serializable
data class EditExpensePane(
    val expenseId: Int? = null,
    val duplicateFromId: Int? = null,
) : PageRoute

@Serializable
data object TagsPane : PageRoute

@Serializable
data object WhatsNew : PageRoute
