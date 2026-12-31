package de.dbauer.expensetracker.shared.ui

import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Uses real back stacks, without showing the screens. */
@OptIn(ExperimentalCoroutinesApi::class)
class NavigationTargetTest {
    private lateinit var main: NavHostController
    private lateinit var content: NavHostController

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        main = createNavController()
        main.graph =
            main.createGraph(startDestination = HomePane()) {
                composable<HomePane> {}
                composable<UpcomingPane> {}
                composable<SettingsPane> {}
            }
        content = createNavController()
        content.graph =
            content.createGraph(startDestination = EmptyPane) {
                composable<EmptyPane> {}
                composable<ExpenseDetailsPane> {}
                composable<EditExpensePane> {}
                composable<TagsPane> {}
                composable<SettingsPaneDefaultCurrency> {}
                composable<SettingsPaneSync> {}
                composable<SettingsPaneAbout> {}
                composable<SettingsPaneLibraries> {}
            }
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createNavController() =
        NavHostController().apply {
            navigatorProvider.addNavigator(ComposeNavigator())
            setViewModelStore(ViewModelStore())
        }

    private fun open(target: NavigationTarget) = navigateTo(target, main, content)

    /** Goes back until the start page and collects what was open, the topmost page first. */
    private fun closeAll(): List<String> =
        buildList {
            while (content.previousBackStackEntry != null) {
                val entry = checkNotNull(content.currentBackStackEntry)
                val name =
                    entry.destination.route
                        .orEmpty()
                        .substringBefore('/')
                        .substringBefore('?')
                        .substringAfterLast('.')
                add(
                    when (name) {
                        "ExpenseDetailsPane" -> {
                            "Details ${entry.toRoute<ExpenseDetailsPane>().expenseId}"
                        }

                        "EditExpensePane" -> {
                            entry.toRoute<EditExpensePane>().let {
                                "Form ${it.expenseId ?: it.duplicateFromId?.let { id -> "copy of $id" } ?: "new"}"
                            }
                        }

                        else -> {
                            name
                        }
                    },
                )
                content.closePage()
            }
        }

    @Test
    fun `another expense replaces the open one`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.ExpenseDetails(2))
        assertEquals(listOf("Details 2"), closeAll())
    }

    @Test
    fun `an expense that is already open stays open`() {
        open(NavigationTarget.ExpenseDetails(1))
        val entry = content.currentBackStackEntry
        open(NavigationTarget.ExpenseDetails(1))
        assertEquals(entry, content.currentBackStackEntry)
    }

    @Test
    fun `an expense in the list closes its form`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(1))
        open(NavigationTarget.ExpenseDetails(1))
        assertEquals(listOf("Details 1"), closeAll())
    }

    @Test
    fun `cancelling a form returns to the page before`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(2))
        open(NavigationTarget.NewExpense)
        open(NavigationTarget.DuplicateExpense(3))
        assertEquals(listOf("Form copy of 3", "Details 1"), closeAll())
    }

    @Test
    fun `tabs close all pages`() {
        listOf(NavigationTarget.Home, NavigationTarget.Upcoming, NavigationTarget.Settings).forEach { tab ->
            open(NavigationTarget.ExpenseDetails(1))
            open(NavigationTarget.EditExpense(1))
            open(tab)
            assertEquals(emptyList(), closeAll())
            val route =
                main
                    .findMainDestination()
                    ?.route
                    ?.let { it::class.simpleName }
            assertEquals("${tab}Pane", route)
        }
    }

    @Test
    fun `settings pages replace each other`() {
        open(NavigationTarget.Settings)
        open(NavigationTarget.About)
        content.navigate(SettingsPaneLibraries)
        open(NavigationTarget.About)
        assertEquals(listOf("SettingsPaneAbout"), closeAll())

        open(NavigationTarget.Tags)
        open(NavigationTarget.DefaultCurrency)
        assertEquals(listOf("SettingsPaneDefaultCurrency"), closeAll())
    }

    @Test
    fun `tags in the settings close a form also if the tags are open on top of it`() {
        open(NavigationTarget.Settings)
        open(NavigationTarget.Tags)
        open(NavigationTarget.NewExpense)
        content.navigate(TagsPane)
        open(NavigationTarget.Tags)
        assertEquals(listOf("TagsPane"), closeAll())
    }

    @Test
    fun `sync problem opens the sync page beside the settings`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.Sync)
        assertEquals(SettingsPane, main.findMainDestination()?.route)
        assertEquals(listOf("SettingsPaneSync"), closeAll())
    }

    @Test
    fun `saving shows the details of the expense`() {
        open(NavigationTarget.NewExpense)
        content.closeSavedForm(expenseId = 5, showDetails = true)
        assertEquals(listOf("Details 5"), closeAll())

        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(2))
        content.closeSavedForm(expenseId = 2, showDetails = true)
        assertEquals(listOf("Details 2"), closeAll())

        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(1))
        content.closeSavedForm(expenseId = 1, showDetails = true)
        assertEquals(listOf("Details 1"), closeAll())
    }

    @Test
    fun `saving can return to the page before`() {
        open(NavigationTarget.Settings)
        open(NavigationTarget.DefaultCurrency)
        open(NavigationTarget.NewExpense)
        content.navigate(TagsPane)
        content.closeSavedForm(expenseId = 5, showDetails = false)
        assertEquals(listOf("SettingsPaneDefaultCurrency"), closeAll())
    }

    @Test
    fun `deleting an expense closes its form and its details`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(1))
        content.navigate(TagsPane)
        content.closeFormOfDeletedExpense(1)
        assertEquals(emptyList(), closeAll())
    }

    @Test
    fun `deleting an expense keeps other forms`() {
        open(NavigationTarget.DuplicateExpense(1))
        content.closeFormOfDeletedExpense(1)
        assertEquals(listOf("Form copy of 1"), closeAll())
    }

    @Test
    fun `closing a page does nothing if none is open`() {
        content.closePage()
        assertEquals(emptyList(), closeAll())
    }

    @Test
    fun `nothing is marked if no page is open`() {
        assertNull(content.findOpenTarget())
    }

    @Test
    fun `the page on the right is marked`() {
        listOf(
            NavigationTarget.ExpenseDetails(1),
            NavigationTarget.Tags,
            NavigationTarget.DefaultCurrency,
            NavigationTarget.Sync,
            NavigationTarget.About,
        ).forEach { target ->
            open(target)
            assertEquals(target, content.findOpenTarget())
        }
        content.navigate(SettingsPaneLibraries)
        assertEquals(NavigationTarget.About, content.findOpenTarget())
    }

    @Test
    fun `an edited expense is marked`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(2))
        assertEquals(NavigationTarget.ExpenseDetails(2), content.findOpenTarget())
        content.navigate(TagsPane)
        assertEquals(NavigationTarget.ExpenseDetails(2), content.findOpenTarget())
    }

    @Test
    fun `new and duplicated expenses are not marked`() {
        listOf(NavigationTarget.NewExpense, NavigationTarget.DuplicateExpense(1)).forEach { form ->
            open(NavigationTarget.Settings)
            open(NavigationTarget.Tags)
            open(form)
            assertNull(content.findOpenTarget())
            content.navigate(TagsPane)
            assertNull(content.findOpenTarget())
            content.popBackStack<EditExpensePane>(inclusive = true)
            assertEquals(NavigationTarget.Tags, content.findOpenTarget())
        }
    }

    @Test
    fun `targets can be saved`() {
        val targets = listOf(NavigationTarget.Home, NavigationTarget.ExpenseDetails(3), NavigationTarget.Sync)
        targets.forEach { target ->
            val saved = Json.encodeToString(NavigationTarget.serializer(), target)
            assertEquals(target, Json.decodeFromString(NavigationTarget.serializer(), saved))
        }
    }
}
