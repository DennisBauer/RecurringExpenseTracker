package de.dbauer.expensetracker.shared.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.data.WhatsNew

/**
 * Shows what is open in the [state].
 *
 * @param mainPane surrounds the tab, for example with the bottom bar
 * @param emptyPane is beside the main pane if no page is open
 */
@Composable
internal fun AppNavDisplay(
    state: AppNavigationState,
    hasTwoPanes: Boolean,
    mainPane: @Composable (content: @Composable () -> Unit) -> Unit,
    emptyPane: @Composable () -> Unit,
    tab: @Composable (MainNavRoute) -> Unit,
    page: @Composable (OpenPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = state.tabs
    val tabEntries =
        tabs.mapIndexed { index, route ->
            NavEntry<Any>(key = route, contentKey = "tab $index", metadata = PaneRole.Main.asMetadata()) {
                tab(route)
            }
        }
    val pageEntries =
        state.pages.map { openPage ->
            val role = PaneRole.FullWindow.takeIf { openPage.route == WhatsNew }
            NavEntry<Any>(
                key = openPage,
                contentKey = "page ${openPage.id}",
                metadata = role?.asMetadata().orEmpty(),
            ) { page(openPage) }
        }
    // Also contains the tabs that aren't open, so they keep their state, for example the scroll position.
    val entries =
        rememberDecoratedNavEntries(
            entries = tabEntries + pageEntries,
            entryDecorators =
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
        )
    NavDisplay(
        entries = state.openTabs.map { entries[tabs.indexOf(it)] } + entries.drop(tabs.size),
        modifier = modifier,
        sceneStrategies = listOf(TwoPaneSceneStrategy(hasTwoPanes, mainPane, emptyPane)),
        transitionSpec = unlessSamePage(defaultTransitionSpec()),
        popTransitionSpec = unlessSamePage(defaultPopTransitionSpec()),
        onBack = state::goBack,
    )
}

/** Resizing the window can move the open page between one and two panes, which shouldn't be animated. */
private fun <T : Any> unlessSamePage(
    transitionSpec: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform,
): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform =
    {
        if (initialState.entries.last().contentKey == targetState.entries.last().contentKey) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            transitionSpec()
        }
    }
