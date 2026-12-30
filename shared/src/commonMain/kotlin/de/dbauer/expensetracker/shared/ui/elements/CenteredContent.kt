package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp

/** Wider content is hard to read. Includes the padding at the sides. */
private val maxContentWidth = 600.dp

/** Uses the whole width up to a maximum. For scrolling content use it after the modifier for scrolling. */
internal fun Modifier.centeredContent(): Modifier =
    this
        .fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = maxContentWidth)
        .fillMaxWidth()

/**
 * For lazy lists, which take the space at the sides as content padding. The list itself keeps the whole width, so that
 * it can be scrolled everywhere.
 *
 * @param content gets the space that is left at each side
 */
@Composable
internal fun CenteredContent(
    modifier: Modifier = Modifier,
    maxWidth: Dp = maxContentWidth,
    content: @Composable (sideSpace: Dp) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        content(((this.maxWidth - maxWidth) / 2).coerceAtLeast(0.dp))
    }
}
