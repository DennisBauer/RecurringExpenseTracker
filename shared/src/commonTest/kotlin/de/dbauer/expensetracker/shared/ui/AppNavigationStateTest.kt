package de.dbauer.expensetracker.shared.ui

import androidx.compose.runtime.saveable.SaverScope
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.data.ExpenseDetailsPane
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.SettingsPaneAbout
import de.dbauer.expensetracker.shared.data.SettingsPaneDefaultCurrency
import de.dbauer.expensetracker.shared.data.SettingsPaneLibraries
import de.dbauer.expensetracker.shared.data.SettingsPaneSync
import de.dbauer.expensetracker.shared.data.TagsPane
import de.dbauer.expensetracker.shared.data.UpcomingPane
import de.dbauer.expensetracker.shared.data.WhatsNew
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppNavigationStateTest {
    private var state = AppNavigationState(HomePane())

    private val formId: Int get() = state.pages.last { it.route is EditExpensePane }.id

    private fun open(target: NavigationTarget) = state.navigateTo(target)

    /** Goes back until no page is open and collects what was open, the topmost page first. */
    private fun closeAll(): List<String> =
        buildList {
            while (state.pages.isNotEmpty()) {
                add(
                    when (val route = state.pages.last().route) {
                        is ExpenseDetailsPane -> {
                            "Details ${route.expenseId}"
                        }

                        is EditExpensePane -> {
                            "Form ${route.expenseId ?: route.duplicateFromId?.let {
                                "copy of $it"
                            } ?: "new"}"
                        }

                        else -> {
                            route::class.simpleName.orEmpty()
                        }
                    },
                )
                state.goBack()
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
        val entry = state.pages.last()
        open(NavigationTarget.ExpenseDetails(1))
        assertEquals(entry, state.pages.last())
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
            assertEquals("${tab}Pane", state.selectedDestination.route::class.simpleName)
        }
    }

    @Test
    fun `settings pages replace each other`() {
        open(NavigationTarget.Settings)
        open(NavigationTarget.About)
        state.push(SettingsPaneLibraries)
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
        state.push(TagsPane)
        open(NavigationTarget.Tags)
        assertEquals(listOf("TagsPane"), closeAll())
    }

    @Test
    fun `sync problem opens the sync page beside the settings`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.Sync)
        assertEquals(SettingsPane, state.selectedDestination.route)
        assertEquals(listOf("SettingsPaneSync"), closeAll())
    }

    @Test
    fun `the sync page stays open if it is opened again`() {
        open(NavigationTarget.Sync)
        val pages = state.pages
        open(NavigationTarget.Sync)
        assertEquals(pages, state.pages)
        open(NavigationTarget.About)
        open(NavigationTarget.Sync)
        assertEquals(listOf("SettingsPaneSync"), closeAll())
    }

    @Test
    fun `saving shows the details of the expense`() {
        open(NavigationTarget.NewExpense)
        state.closeSavedForm(formId, expenseId = 5, showDetails = true)
        assertEquals(listOf("Details 5"), closeAll())

        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(2))
        state.closeSavedForm(formId, expenseId = 2, showDetails = true)
        assertEquals(listOf("Details 2"), closeAll())

        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(1))
        state.closeSavedForm(formId, expenseId = 1, showDetails = true)
        assertEquals(listOf("Details 1"), closeAll())
    }

    @Test
    fun `saving can return to the page before`() {
        open(NavigationTarget.Settings)
        open(NavigationTarget.DefaultCurrency)
        open(NavigationTarget.NewExpense)
        state.push(TagsPane)
        state.closeSavedForm(formId, expenseId = 5, showDetails = false)
        assertEquals(listOf("SettingsPaneDefaultCurrency"), closeAll())
    }

    @Test
    fun `deleting an expense closes its form and its details`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(1))
        state.push(TagsPane)
        state.closeFormOfDeletedExpense(1)
        assertEquals(emptyList(), closeAll())
    }

    @Test
    fun `deleting an expense keeps other forms`() {
        open(NavigationTarget.DuplicateExpense(1))
        state.closeFormOfDeletedExpense(1)
        assertEquals(listOf("Form copy of 1"), closeAll())
    }

    @Test
    fun `closing a page does nothing if none is open`() {
        state.closePage()
        assertEquals(emptyList(), closeAll())
    }

    @Test
    fun `nothing is marked if no page is open`() {
        assertNull(state.findOpenTarget())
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
            assertEquals(target, state.findOpenTarget())
        }
        state.push(SettingsPaneLibraries)
        assertEquals(NavigationTarget.About, state.findOpenTarget())
    }

    @Test
    fun `an edited expense is marked`() {
        open(NavigationTarget.ExpenseDetails(1))
        open(NavigationTarget.EditExpense(2))
        assertEquals(NavigationTarget.ExpenseDetails(2), state.findOpenTarget())
        state.push(TagsPane)
        assertEquals(NavigationTarget.ExpenseDetails(2), state.findOpenTarget())
    }

    @Test
    fun `new and duplicated expenses are not marked`() {
        listOf(NavigationTarget.NewExpense, NavigationTarget.DuplicateExpense(1)).forEach { form ->
            open(NavigationTarget.Settings)
            open(NavigationTarget.Tags)
            open(form)
            assertNull(state.findOpenTarget())
            state.push(TagsPane)
            assertNull(state.findOpenTarget())
            state.closeForm(formId)
            assertEquals(NavigationTarget.Tags, state.findOpenTarget())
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

    @Test
    fun `going back closes pages and then returns to the start tab`() {
        open(NavigationTarget.Upcoming)
        open(NavigationTarget.ExpenseDetails(1))
        state.goBack()
        assertEquals(UpcomingPane to emptyList(), state.selectedTab to state.pages)
        state.goBack()
        assertEquals<MainNavRoute>(HomePane(), state.selectedTab)
        state.goBack()
        assertEquals<MainNavRoute>(HomePane(), state.selectedTab)
    }

    @Test
    fun `the start tab keeps its arguments`() {
        state = AppNavigationState(HomePane(showArchived = true))
        open(NavigationTarget.Upcoming)
        open(NavigationTarget.Home)
        assertEquals<MainNavRoute>(HomePane(showArchived = true), state.selectedTab)
        assertEquals(mainDestinations.first(), state.selectedDestination)
    }

    @Test
    fun `every tab can be the start tab`() {
        mainDestinations.forEach { start ->
            state = AppNavigationState(start.route)
            assertEquals(start, state.selectedDestination)
            assertEquals(listOf(start.route), state.openTabs)
            (mainDestinations - start).forEach { other ->
                state.navigateTo(
                    when (other.route) {
                        is HomePane -> NavigationTarget.Home
                        UpcomingPane -> NavigationTarget.Upcoming
                        SettingsPane -> NavigationTarget.Settings
                    },
                )
                assertEquals(other, state.selectedDestination)
                assertEquals(listOf(start.route, other.route), state.openTabs)
            }
        }
    }

    @Test
    fun `every opened page has its own id`() {
        val ids = mutableListOf<Int>()
        repeat(2) {
            open(NavigationTarget.Tags)
            ids += state.pages.last().id
            open(NavigationTarget.NewExpense)
            ids += state.pages.last().id
            state.push(TagsPane)
            ids += state.pages.last().id
            open(NavigationTarget.Home)
        }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `the same form stays open without input and is replaced with input`() {
        open(NavigationTarget.NewExpense)
        val firstForm = formId
        state.push(TagsPane)
        open(NavigationTarget.NewExpense)
        assertEquals(listOf(firstForm), state.pages.map { it.id })

        state.registerForm(firstForm) { true }
        open(NavigationTarget.NewExpense)
        assertEquals(1, state.pages.size)
        assertNotEquals(firstForm, formId)
        assertFalse(state.hasUnsavedInput)
    }

    @Test
    fun `unsaved input counts until the form is closed`() {
        open(NavigationTarget.EditExpense(1))
        assertFalse(state.hasUnsavedInput)
        var hasInput = false
        state.registerForm(formId) { hasInput }
        state.push(TagsPane)
        assertFalse(state.hasUnsavedInput)
        // The form is covered by the tags, but still has to be asked.
        hasInput = true
        assertTrue(state.hasUnsavedInput)
        state.closeForm(formId)
        assertFalse(state.hasUnsavedInput)
        assertEquals(emptyList(), closeAll())
    }

    @Test
    fun `a form that was replaced does not change the unsaved input`() {
        open(NavigationTarget.EditExpense(1))
        val oldForm = formId
        open(NavigationTarget.EditExpense(2))
        state.registerForm(oldForm) { true }
        assertFalse(state.hasUnsavedInput)
        state.registerForm(formId) { true }
        state.registerForm(oldForm) { false }
        assertTrue(state.hasUnsavedInput)
    }

    @Test
    fun `a page that was already left closes nothing else`() {
        open(NavigationTarget.EditExpense(1))
        val oldForm = formId
        open(NavigationTarget.EditExpense(2))
        state.closeSavedForm(oldForm, expenseId = 1, showDetails = true)
        state.closeForm(oldForm)
        state.closePage(oldForm)
        assertEquals(listOf("Form 2"), closeAll())
    }

    @Test
    fun `the state can be saved`() {
        val pages =
            listOf(
                ExpenseDetailsPane(1),
                EditExpensePane(expenseId = 1),
                EditExpensePane(duplicateFromId = 2),
                TagsPane,
                SettingsPaneDefaultCurrency,
                SettingsPaneSync,
                SettingsPaneAbout,
                SettingsPaneLibraries,
                WhatsNew,
            )
        state = AppNavigationState(HomePane(showArchived = true))
        open(NavigationTarget.Settings)
        pages.forEach { state.push(it) }
        state.registerForm(formId) { true }

        val saver = AppNavigationState.saver(UnsavedInput())
        val saved = with(saver) { assertNotNull(SaverScope { true }.save(state)) }
        val restored = assertNotNull(saver.restore(saved))
        assertEquals(state.pages, restored.pages)
        assertEquals(state.startTab to state.selectedTab, restored.startTab to restored.selectedTab)
        // The view model with the input is gone as well.
        assertFalse(restored.hasUnsavedInput)
        restored.push(TagsPane)
        assertTrue(restored.pages.last().id > state.pages.last().id)
    }

    /** Notifications and the widget of older versions contain them. */
    @Test
    fun `the saved names of the tabs stay the same`() {
        val prefix = "{\"type\":\"de.dbauer.expensetracker.shared.data"
        assertEquals("$prefix.UpcomingPane\"}", Json.encodeToString<MainNavRoute>(UpcomingPane))
        assertEquals("$prefix.SettingsPane\"}", Json.encodeToString<MainNavRoute>(SettingsPane))
        assertEquals(
            "$prefix.HomePane\",\"showArchived\":true}",
            Json.encodeToString<MainNavRoute>(HomePane(true)),
        )
    }
}
