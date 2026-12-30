package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner

private val mainPaneWidth = 412.dp

/**
 * Shows the main pane beside the content pane. If there is only space for one, the main pane is the start page of the
 * content pane instead, so every other page covers it, with the usual transitions and back gestures.
 *
 * @param isMainPaneVisible false if the content needs the whole width
 * @param isPageOpen if a page is open in the content pane, which is closed first when going back
 * @param emptyPane the start page of the content pane if the main pane is beside it
 * @param contentPane has to show its parameter as start page
 */
@Composable
internal fun TwoPaneLayout(
    hasTwoPanes: Boolean,
    isMainPaneVisible: Boolean,
    isPageOpen: Boolean,
    mainPane: @Composable () -> Unit,
    emptyPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentPane: @Composable (startPage: @Composable () -> Unit) -> Unit,
) {
    val viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
    // Keeps the state of the main pane while it is covered, and when it changes its position.
    val stateHolder = rememberSaveableStateHolder()
    val currentMainPane by rememberUpdatedState(mainPane)
    // The most recently shown pane would go back first, and after switching tabs this is the main pane.
    val isMainPaneBackEnabled by rememberUpdatedState(!hasTwoPanes || !isPageOpen)
    val movableMainPane =
        remember {
            movableContentOf {
                stateHolder.SaveableStateProvider("main") {
                    val dispatcherOwner = rememberNavigationEventDispatcherOwner(enabled = isMainPaneBackEnabled)
                    CompositionLocalProvider(
                        // As start page it would get another owner, but its view models have to stay the same.
                        LocalViewModelStoreOwner provides viewModelStoreOwner,
                        LocalNavigationEventDispatcherOwner provides dispatcherOwner,
                    ) {
                        currentMainPane()
                    }
                }
            }
        }

    Row(modifier = modifier) {
        val isBeside = hasTwoPanes && isMainPaneVisible
        if (isBeside) {
            Box(
                modifier =
                    Modifier
                        .width(mainPaneWidth)
                        .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
            ) {
                movableMainPane()
            }
            VerticalDivider()
        }
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .conditionalStartInsets(isConsumed = isBeside),
        ) {
            contentPane { if (hasTwoPanes) emptyPane() else movableMainPane() }
        }
    }
}

@Composable
private fun Modifier.conditionalStartInsets(isConsumed: Boolean): Modifier =
    if (isConsumed) consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else this
