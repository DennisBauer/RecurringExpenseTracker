package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TwoPaneSceneTest {
    private val backStack = mutableStateListOf("Home")
    private var hasTwoPanes by mutableStateOf(true)
    private var isSearchActive by mutableStateOf(false)
    private var mainPaneStarts = 0
    private val input = DirectNavigationEventInput()
    private val dispatcherOwner =
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(input) }
        }

    @Composable
    private fun Screen(name: String) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        Column(modifier = Modifier.testTag(name)) {
            Text(text = "$name $count", modifier = Modifier.clickable { count++ })
        }
        if (name == "Home") {
            NavigationBackHandler(
                state = rememberNavigationEventState(NavigationEventInfo.None),
                isBackEnabled = isSearchActive,
                onBackCompleted = { isSearchActive = false },
            )
        }
    }

    private fun test(block: ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides dispatcherOwner) {
                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier.fillMaxSize(),
                        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                        sceneStrategies =
                            listOf(
                                TwoPaneSceneStrategy(
                                    hasTwoPanes = hasTwoPanes,
                                    mainPane = { content ->
                                        remember { mainPaneStarts++ }
                                        Column(modifier = Modifier.testTag("main")) { content() }
                                    },
                                    emptyPane = { Text("Nothing open") },
                                ),
                            ),
                        entryProvider = { key ->
                            val role =
                                when (key) {
                                    "Home", "Settings" -> PaneRole.Main
                                    "News" -> PaneRole.FullWindow
                                    else -> null
                                }
                            NavEntry(key, metadata = role?.asMetadata().orEmpty()) { Screen(it) }
                        },
                    )
                }
            }
            block()
        }

    private fun ComposeUiTest.isShown(text: String) =
        onAllNodes(
            androidx.compose.ui.test
                .hasText(text),
        ).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.pixels(tag: String) =
        onNodeWithTag(tag)
            .captureToImage()
            .toPixelMap()
            .buffer
            .toList()

    private fun ComposeUiTest.gesture(progress: Float) =
        runOnIdle { input.backProgressed(NavigationEvent(progress = progress)) }

    @Test
    fun `the main pane stays still while a page opens`() =
        test {
            onNodeWithText("Home 0").performClick()
            waitForIdle()
            val before = pixels("main")
            mainClock.autoAdvance = false
            backStack.add("Details")
            repeat(5) {
                mainClock.advanceTimeBy(100)
                assertEquals(before, pixels("main"))
            }
            assertTrue(isShown("Nothing open"), "the empty pane should still fade out")
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(isShown("Details 0") && isShown("Home 1") && !isShown("Nothing open"))
            assertEquals(1, mainPaneStarts)
        }

    @Test
    fun `resizing keeps the state of both panes`() =
        test {
            onNodeWithText("Home 0").performClick()
            backStack.add("Details")
            onNodeWithText("Details 0").performClick()
            hasTwoPanes = false
            waitForIdle()
            onNodeWithText("Details 1").assertIsDisplayed()
            assertTrue(!isShown("Home 1"))
            hasTwoPanes = true
            waitForIdle()
            assertTrue(isShown("Details 1") && isShown("Home 1"))
            hasTwoPanes = false
            runOnIdle { input.backCompleted() }
            waitForIdle()
            assertTrue(isShown("Home 1") && !isShown("Details 1"))
        }

    @Test
    fun `the page follows the back gesture`() =
        test {
            backStack.add("Details")
            waitForIdle()
            val before = pixels("main")
            runOnIdle { input.backStarted(NavigationEvent()) }
            gesture(0.5f)
            waitForIdle()
            assertTrue(isShown("Details 0") && isShown("Nothing open"))
            assertEquals(before, pixels("main"))
            runOnIdle { input.backCancelled() }
            waitForIdle()
            assertTrue(isShown("Details 0") && !isShown("Nothing open"))
            assertEquals(listOf("Home", "Details"), backStack.toList())

            runOnIdle { input.backStarted(NavigationEvent()) }
            gesture(0.7f)
            runOnIdle { input.backCompleted() }
            waitForIdle()
            assertTrue(!isShown("Details 0") && isShown("Nothing open"))
            assertEquals(listOf("Home"), backStack.toList())
        }

    @Test
    fun `back closes the page before the search`() =
        test {
            isSearchActive = true
            backStack.add("Details")
            waitForIdle()
            runOnIdle { input.backCompleted() }
            waitForIdle()
            assertEquals(listOf("Home") to true, backStack.toList() to isSearchActive)
            runOnIdle { input.backCompleted() }
            waitForIdle()
            assertEquals(listOf("Home") to false, backStack.toList() to isSearchActive)
        }

    @Test
    fun `back in another tab returns to the start tab`() =
        test {
            hasTwoPanes = false
            backStack.add("Settings")
            waitForIdle()
            assertTrue(isShown("Settings 0") && !isShown("Home 0"))
            runOnIdle { input.backCompleted() }
            waitForIdle()
            assertTrue(isShown("Home 0") && !isShown("Settings 0"))
            assertEquals(1, mainPaneStarts)
        }

    @Test
    fun `whats new covers both panes`() =
        test {
            backStack.add("News")
            waitForIdle()
            assertTrue(isShown("News 0") && !isShown("Home 0") && !isShown("Nothing open"))
        }

    @Test
    fun `another page has its own state`() =
        test {
            backStack.add("Details")
            onNodeWithText("Details 0").performClick()
            waitForIdle()
            backStack[1] = "Tags"
            waitForIdle()
            assertTrue(isShown("Tags 0") && !isShown("Details 1"))
            backStack[1] = "Details"
            waitForIdle()
            onNodeWithText("Details 0").assertIsDisplayed()
        }
}
