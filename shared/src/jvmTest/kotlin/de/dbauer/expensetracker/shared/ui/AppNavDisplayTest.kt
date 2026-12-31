package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.TagsPane
import de.dbauer.expensetracker.shared.data.WhatsNew
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every screen counts clicks, once in the saved state (first number) and once in its view model (second number). */
@OptIn(ExperimentalTestApi::class)
class AppNavDisplayTest {
    private val state = AppNavigationState(HomePane())
    private var hasTwoPanes by mutableStateOf(false)
    private var suffix by mutableStateOf("")
    private val clearedScreens = mutableListOf<String>()

    private inner class CounterViewModel(private val name: String) : ViewModel() {
        var count by mutableIntStateOf(0)

        override fun onCleared() {
            clearedScreens += name
        }
    }

    @Composable
    private fun Screen(
        name: String,
        suffix: String,
        viewModel: CounterViewModel = viewModel { CounterViewModel(name) },
    ) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        Text(
            text = "$name $count ${viewModel.count}$suffix",
            modifier =
                Modifier.clickable {
                    count++
                    viewModel.count++
                },
        )
    }

    private fun test(block: ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            val owner =
                object : ViewModelStoreOwner {
                    override val viewModelStore = ViewModelStore()
                }
            setContent {
                // Read here, so that a screen only gets a new value if the display uses the new lambdas.
                val currentSuffix = suffix
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    AppNavDisplay(
                        state = state,
                        hasTwoPanes = hasTwoPanes,
                        mainPane = { content -> Column { content() } },
                        emptyPane = { Text("Nothing open") },
                        tab = { Screen(it::class.simpleName.orEmpty(), currentSuffix) },
                        page = { Screen(it.route::class.simpleName.orEmpty(), currentSuffix) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            block()
        }

    private fun ComposeUiTest.click(text: String) = onNodeWithText(text).performClick()

    private fun ComposeUiTest.assertShown(vararg texts: String) =
        texts.forEach { onNodeWithText(it).assertIsDisplayed() }

    private fun ComposeUiTest.assertNotShown(text: String) =
        assertEquals(0, onAllNodesWithText(text).fetchSemanticsNodes().size, text)

    private fun ComposeUiTest.open(target: NavigationTarget) = runOnIdle { state.navigateTo(target) }

    @Test
    fun `all tabs keep their state`() =
        test {
            click("HomePane 0 0")
            open(NavigationTarget.Upcoming)
            click("UpcomingPane 0 0")
            open(NavigationTarget.Settings)
            click("SettingsPane 0 0")
            open(NavigationTarget.Upcoming)
            assertShown("UpcomingPane 1 1")
            assertNotShown("SettingsPane 1 1")
            open(NavigationTarget.Home)
            assertShown("HomePane 1 1")
            open(NavigationTarget.Settings)
            assertShown("SettingsPane 1 1")
            assertEquals(emptyList(), clearedScreens)
        }

    @Test
    fun `a second new expense starts empty`() =
        test {
            open(NavigationTarget.NewExpense)
            click("EditExpensePane 0 0")
            runOnIdle { state.registerForm(state.pages.last().id) { true } }
            open(NavigationTarget.NewExpense)
            assertShown("EditExpensePane 0 0")
            assertNotShown("EditExpensePane 1 1")
            runOnIdle { assertEquals(listOf("EditExpensePane"), clearedScreens) }
        }

    @Test
    fun `a page keeps its state below another one and loses it when it is closed`() =
        test {
            open(NavigationTarget.EditExpense(1))
            click("EditExpensePane 0 0")
            runOnIdle { state.push(TagsPane) }
            assertShown("TagsPane 0 0")
            runOnIdle { state.goBack() }
            assertShown("EditExpensePane 1 1")
            runOnIdle { assertEquals(listOf("TagsPane"), clearedScreens) }
            runOnIdle { state.goBack() }
            assertShown("HomePane 0 0")
            runOnIdle { assertEquals(listOf("TagsPane", "EditExpensePane"), clearedScreens) }
        }

    @Test
    fun `resizing keeps the state and does not animate the open page`() =
        test {
            click("HomePane 0 0")
            open(NavigationTarget.ExpenseDetails(1))
            click("ExpenseDetailsPane 0 0")
            waitForIdle()
            mainClock.autoAdvance = false
            listOf(true, false, true).forEach { twoPanes ->
                hasTwoPanes = twoPanes
                // Much shorter than the animation.
                repeat(4) { mainClock.advanceTimeByFrame() }
                assertShown("ExpenseDetailsPane 1 1")
                if (twoPanes) assertShown("HomePane 1 1") else assertNotShown("HomePane 1 1")
            }
        }

    @Test
    fun `the news cover both panes`() =
        test {
            hasTwoPanes = true
            assertShown("HomePane 0 0", "Nothing open")
            runOnIdle { state.push(WhatsNew) }
            assertShown("WhatsNew 0 0")
            assertNotShown("HomePane 0 0")
            runOnIdle { state.goBack() }
            assertShown("HomePane 0 0", "Nothing open")
        }

    /** For example the grid mode or a new permission. */
    @Test
    fun `new values reach the open screens`() =
        test {
            hasTwoPanes = true
            open(NavigationTarget.ExpenseDetails(1))
            suffix = " new"
            assertShown("HomePane 0 0 new", "ExpenseDetailsPane 0 0 new")
        }
}
