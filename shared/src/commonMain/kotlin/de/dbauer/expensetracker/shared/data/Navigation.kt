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
object UpcomingPane : MainNavRoute

@Serializable
object SettingsPane : MainNavRoute

@Serializable
object SettingsPaneAbout

@Serializable
object SettingsPaneLibraries

@Serializable
object SettingsPaneDefaultCurrency

@Serializable
object SettingsPaneSync

/** Start page of the content pane, nothing is open. */
@Serializable
object EmptyPane

@Serializable
data class ExpenseDetailsPane(val expenseId: Int)

/** @property duplicateFromId the expense a new one is prefilled with, if [expenseId] is null */
@Serializable
class EditExpensePane(
    val expenseId: Int? = null,
    val duplicateFromId: Int? = null,
)

@Serializable
object TagsPane

@Serializable
object WhatsNew

inline fun <reified T : Any> NavDestination?.isInRoute(vararg routes: T): Boolean {
    return routes.any { route -> this?.hasRoute(route::class) == true }
}
