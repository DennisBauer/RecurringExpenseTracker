package de.dbauer.expensetracker.shared.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.launch

private val mainPaneWidth = 412.dp
private const val PANE_KEY = "pane"
private const val EMPTY_PANE = "empty"
private const val TRANSITION_MILLIS = 700

/** Where an entry is shown. Entries without it are pages, which cover the main pane if there is only space for one. */
internal enum class PaneRole {
    /** The lists and the settings. */
    Main,

    /** Covers the whole window, also if there is space for two panes. */
    FullWindow,
    ;

    fun asMetadata(): Map<String, Any> = mapOf(PANE_KEY to this)
}

private val NavEntry<*>.role: PaneRole?
    get() = metadata[PANE_KEY] as? PaneRole

/**
 * Shows the main pane, with the open page beside it if there is space for two.
 *
 * @param mainPane surrounds the entry of the main pane, for example with the bottom bar
 * @param emptyPane is beside the main pane if no page is open
 */
internal class TwoPaneSceneStrategy<T : Any>(
    private val hasTwoPanes: Boolean,
    private val mainPane: @Composable (content: @Composable () -> Unit) -> Unit,
    private val emptyPane: @Composable () -> Unit,
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        val top = entries.last()
        val isPageOpen = top.role != PaneRole.Main
        // One page alone is what Navigation shows by default.
        if (top.role == PaneRole.FullWindow || (isPageOpen && !hasTwoPanes)) return null
        return TwoPaneScene(
            mainEntries = entries.filter { it.role == PaneRole.Main },
            pageEntries = entries.filter { it.role == null },
            previousEntries = entries.dropLast(1),
            hasTwoPanes = hasTwoPanes,
            mainPane = mainPane,
            emptyPane = emptyPane,
            onBack = onBack,
        )
    }
}

private data class TwoPaneScene<T : Any>(
    val mainEntries: List<NavEntry<T>>,
    val pageEntries: List<NavEntry<T>>,
    override val previousEntries: List<NavEntry<T>>,
    val hasTwoPanes: Boolean,
    val mainPane: @Composable (content: @Composable () -> Unit) -> Unit,
    val emptyPane: @Composable () -> Unit,
    val onBack: () -> Unit,
) : Scene<T> {
    // Always the same, so that Navigation doesn't animate the whole window if only one pane changes.
    override val key: Any = "TwoPaneScene"

    override val entries: List<NavEntry<T>> = listOfNotNull(mainEntries.last(), pageEntries.lastOrNull())

    override val content: @Composable () -> Unit = {
        val isPageOpen = pageEntries.isNotEmpty()
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    if (hasTwoPanes) {
                        Modifier
                            .width(mainPaneWidth)
                            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                    } else {
                        Modifier.weight(1f)
                    },
            ) {
                // Going back closes the open page first, then for example the search in the main pane.
                val dispatcherOwner = rememberNavigationEventDispatcherOwner(enabled = !isPageOpen)
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides dispatcherOwner) {
                    mainPane {
                        AnimatedPane(entries = mainEntries, isBackEnabled = mainEntries.size > 1, onBack = onBack)
                    }
                }
            }
            if (hasTwoPanes) {
                VerticalDivider()
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
                ) {
                    AnimatedPane(
                        entries = pageEntries,
                        isBackEnabled = isPageOpen,
                        onBack = onBack,
                        emptyPane = emptyPane,
                    )
                }
            }
        }
    }
}

/** Shows the last entry. Changes are animated and follow the back gesture, without the pane beside it. */
@Composable
private fun <T : Any> AnimatedPane(
    entries: List<NavEntry<T>>,
    isBackEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    emptyPane: @Composable () -> Unit = {},
) {
    val current = entries.lastOrNull()?.contentKey ?: EMPTY_PANE
    val previous = entries.getOrNull(entries.lastIndex - 1)?.contentKey ?: EMPTY_PANE

    val backState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(state = backState, isBackEnabled = isBackEnabled, onBackCompleted = onBack)
    val gesture = backState.transitionState as? NavigationEventTransitionState.InProgress

    val transitionState = remember { SeekableTransitionState(current) }
    if (gesture != null && isBackEnabled) {
        val progress = gesture.latestEvent.progress
        LaunchedEffect(progress, previous) { transitionState.seekTo(progress, previous) }
    } else {
        LaunchedEffect(current) {
            if (transitionState.currentState != current) {
                transitionState.animateTo(current)
            } else if (transitionState.targetState != current) {
                // The gesture was cancelled.
                val millis = (transitionState.fraction * TRANSITION_MILLIS).toInt()
                animate(transitionState.fraction, 0f, animationSpec = tween(millis)) { value, _ ->
                    launch { if (value > 0f) transitionState.seekTo(value) else transitionState.snapTo(current) }
                }
            }
        }
    }

    // A closed page is no longer part of the entries, but still visible until the animation ends.
    val visibleEntries = remember { mutableMapOf<Any, NavEntry<T>>() }
    val transition = rememberTransition(transitionState)
    transition.AnimatedContent(
        modifier = modifier.fillMaxSize(),
        transitionSpec = { fadeIn(tween(TRANSITION_MILLIS)) togetherWith fadeOut(tween(TRANSITION_MILLIS)) },
    ) { key ->
        val entry = entries.lastOrNull { it.contentKey == key } ?: visibleEntries[key]
        if (entry != null) {
            entry.Content()
        } else if (key == EMPTY_PANE) {
            emptyPane()
        }
    }
    SideEffect {
        entries.forEach { visibleEntries[it.contentKey] = it }
        visibleEntries.keys.retainAll(
            entries.map { it.contentKey }.toSet() +
                setOf(transitionState.currentState, transitionState.targetState),
        )
    }
}
