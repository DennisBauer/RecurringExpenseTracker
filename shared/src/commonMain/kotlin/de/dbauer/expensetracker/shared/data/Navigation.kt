package de.dbauer.expensetracker.shared.data

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

data class BottomNavigation(
    val route: MainNavRoute,
    val name: StringResource,
    val icon: ImageVector,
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

@Serializable
data object SettingsPaneAbout : PageRoute

@Serializable
data object SettingsPaneLibraries : PageRoute

@Serializable
data object SettingsPaneDefaultCurrency : PageRoute

@Serializable
data object SettingsPaneSync : PageRoute

/** Start page of the content pane, nothing is open. */
@Serializable
object EmptyPane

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

inline fun <reified T : Any> NavDestination?.isInRoute(vararg routes: T): Boolean {
    return routes.any { route -> this?.hasRoute(route::class) == true }
}
