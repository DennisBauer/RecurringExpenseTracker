package de.dbauer.expensetracker.shared.ui.upcomingexpenses

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.elements.RingSegment
import de.dbauer.expensetracker.shared.ui.elements.RingStyle
import de.dbauer.expensetracker.shared.ui.elements.SecondaryText
import de.dbauer.expensetracker.shared.ui.elements.SegmentRing
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.PaymentsSum
import de.dbauer.expensetracker.shared.viewmodel.UpcomingMonth
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.upcoming_overdue
import recurringexpensetracker.shared.generated.resources.upcoming_paid_section
import recurringexpensetracker.shared.generated.resources.upcoming_ring_description
import recurringexpensetracker.shared.generated.resources.upcoming_section_upcoming
import recurringexpensetracker.shared.generated.resources.upcoming_to_pay
import kotlin.math.roundToInt

private val ringSize = 176.dp
private val smallRingSize = 40.dp
private val legendSpacing = 20.dp
private val minLegendWidth = 150.dp

/** For past months what was paid, otherwise what is left to pay. */
private val UpcomingMonth.mainSum: PaymentsSum
    get() = if (isPast) paid else toPay

internal val UpcomingMonth.isIncomplete: Boolean
    get() = paid.isIncomplete || toPay.isIncomplete

@Composable
private fun UpcomingMonth.getMainLabel(): String =
    stringResource(if (isPast) Res.string.upcoming_paid_section else Res.string.upcoming_to_pay)

/**
 * Ring and legend with the sums of a month. The small version is a bar with a small ring, the month and one sum.
 *
 * The ring and the month are laid out for the large version and move to their places in [SlimLayout] when it shrinks.
 * The sum has no free way from the middle of the ring to the end of the bar, so it is faded.
 *
 * @param expansion 1 for the large version, 0 for the small one
 */
@Composable
internal fun UpcomingSummary(
    month: UpcomingMonth,
    expansion: () -> Float,
    modifier: Modifier = Modifier,
) {
    val transition = remember(expansion) { SummaryTransition(expansion) }
    val fontScale = LocalDensity.current.fontScale
    Box(modifier = modifier.fillMaxWidth().onPlaced { transition.root = it }) {
        SlimLayout(month = month, transition = transition)
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val neededWidth = ringSize * fontScale.coerceIn(1f, 1.4f) + legendSpacing + minLegendWidth * fontScale
            if (maxWidth >= neededWidth) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(legendSpacing),
                    modifier = Modifier.widthIn(max = 560.dp),
                ) {
                    MonthRing(month = month, transition = transition)
                    Legend(month = month, transition = transition, modifier = Modifier.weight(1f))
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MonthRing(month = month, transition = transition)
                    Legend(month = month, transition = transition)
                }
            }
        }
    }
}

/**
 * The small version with empty places for the ring and the month. It also determines the height of the bar.
 *
 * @param transition null if only the height is needed
 */
@Composable
internal fun SlimLayout(
    month: UpcomingMonth,
    modifier: Modifier = Modifier,
    transition: SummaryTransition? = null,
) {
    fun Modifier.target(element: SummaryElement) =
        if (transition == null) this else onPlaced { transition.onSlimPlaced(element, it) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                // Everything is also in the large version.
                .clearAndSetSemantics {},
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
        Box(modifier = Modifier.size(smallRingSize * fontScale).target(SummaryElement.Ring))
        // Without a height it would have no position.
        Box(modifier = Modifier.weight(1f).height(1.dp).target(SummaryElement.Title))
        Column(
            horizontalAlignment = Alignment.End,
            modifier =
                Modifier
                    .maxWidthFraction(0.6f)
                    .faded { if (transition == null) 0f else 1 - transition.expansion() * 1.6f },
        ) {
            // Always one line, because the height of the bar is the same for all months.
            SumText(text = month.mainSum.text, style = MaterialTheme.typography.titleMedium)
            SecondaryText(text = month.getMainLabel())
        }
    }
}

/** Leaves the rest of the available width to the other elements, but does not take more than it needs. */
private fun Modifier.maxWidthFraction(fraction: Float) =
    layout { measurable, constraints ->
        val maxWidth = (constraints.maxWidth * fraction).roundToInt()
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = maxWidth))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/** Shrinks without a minimum size, because a sum that is cut off would look like a smaller one. */
@Composable
private fun SumText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    Text(text = text, style = style, color = color, softWrap = false, modifier = modifier.shrinkToWidth())
}

private fun Modifier.shrinkToWidth() =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val width = minOf(placeable.width, constraints.maxWidth)
        layout(width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val scale = if (placeable.width > 0) width.toFloat() / placeable.width else 1f
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
        }
    }

/**
 * Not drawn at all while it is invisible, because the layer can lose its transparency when the content changes then.
 *
 * @param alpha can also be outside of 0 to 1
 */
private fun Modifier.faded(alpha: () -> Float) =
    graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }
        .drawWithContent { if (alpha() > 0f) drawContent() }

/** @property bias the part of the element that is moved exactly to its place, 0 for the start and 0.5 for the center */
internal enum class SummaryElement(val bias: Float) {
    Ring(0.5f),
    Title(0f),
}

/** Moves the elements of the summary between their places in both versions. */
@Stable
internal class SummaryTransition(val expansion: () -> Float) {
    var root: LayoutCoordinates? = null

    private val fullBounds = mutableStateMapOf<SummaryElement, Rect>()
    private val slimBounds = mutableStateMapOf<SummaryElement, Rect>()

    fun onSlimPlaced(
        element: SummaryElement,
        coordinates: LayoutCoordinates,
    ) {
        slimBounds[element] = getBounds(coordinates) ?: return
    }

    /** Shrinks the element too if there is less space for it in the small version. */
    fun Modifier.moved(element: SummaryElement): Modifier =
        onPlaced { coordinates -> getBounds(coordinates)?.let { fullBounds[element] = it } }
            .graphicsLayer {
                val full = fullBounds[element] ?: return@graphicsLayer
                val slim = slimBounds[element] ?: return@graphicsLayer
                val progress = 1 - expansion()
                val scale = lerp(1f, minOf(slim.width / full.width, 1f), progress)
                scaleX = scale
                scaleY = scale
                translationX = (slim.anchorX(element) - full.anchorX(element)) * progress
                translationY = (slim.center.y - full.center.y) * progress
                transformOrigin = TransformOrigin(element.bias, 0.5f)
            }

    /** For what is only in the large version. Gone early, because the month moves over it. */
    fun getDetailsAlpha(): Float = expansion() * 2 - 1

    private fun Rect.anchorX(element: SummaryElement) = left + width * element.bias

    private fun getBounds(coordinates: LayoutCoordinates): Rect? =
        root?.takeIf { it.isAttached }?.localBoundingBoxOf(coordinates, clipBounds = false)
}

@Composable
private fun MonthRing(
    month: UpcomingMonth,
    transition: SummaryTransition,
    modifier: Modifier = Modifier,
) {
    val sums = listOf(month.paid.value, month.overdue.value, month.upcoming.value).map { it.coerceAtLeast(0.0) }
    val total = sums.sum()
    val colors = listOf(paidColor, overdueColor, upcomingColor)
    val segments =
        sums.mapIndexed { index, sum ->
            val share by animateFloatAsState(if (total > 0) (sum / total).toFloat() else 0f)
            RingSegment(share.toDouble(), colors[index])
        }
    val smallScale = smallRingSize / ringSize
    with(transition) {
        SegmentRing(
            segments = segments,
            contentDescription =
                stringResource(
                    Res.string.upcoming_ring_description,
                    month.title,
                    month.paid.text,
                    month.overdue.text,
                    month.upcoming.text,
                ),
            size = ringSize,
            style = {
                // The ring is scaled as a whole, but its line should not get that thin.
                val scale = lerp(smallScale, 1f, transition.expansion())
                RingStyle(
                    lineWidth = lerp(6.dp, 14.dp, transition.expansion()) / scale,
                    gap = lerp(2.dp, 4.dp, transition.expansion()) / scale,
                )
            },
            modifier = modifier.moved(SummaryElement.Ring),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.faded { getDetailsAlpha() },
            ) {
                SumText(text = month.mainSum.text, style = MaterialTheme.typography.headlineMedium)
                Text(text = month.getMainLabel(), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun Legend(
    month: UpcomingMonth,
    transition: SummaryTransition,
    modifier: Modifier = Modifier,
) {
    // The description of the ring already says the same.
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.clearAndSetSemantics {}) {
        with(transition) {
            Text(
                text = month.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.moved(SummaryElement.Title),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.faded { transition.getDetailsAlpha() },
        ) {
            LegendRow(stringResource(Res.string.upcoming_paid_section), month.paid, paidColor)
            LegendRow(stringResource(Res.string.upcoming_overdue), month.overdue, overdueColor)
            LegendRow(stringResource(Res.string.upcoming_section_upcoming), month.upcoming, upcomingColor)
        }
    }
}

@Composable
private fun LegendRow(
    label: String,
    sum: PaymentsSum,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(modifier = Modifier.size(14.dp).background(color, CircleShape))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.weight(1f)) {
            SumText(
                text = sum.text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val paidColor: Color
    @Composable get() = MaterialTheme.colorScheme.primary

private val overdueColor: Color
    @Composable get() = MaterialTheme.colorScheme.error

private val upcomingColor: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)

@Preview
@Composable
private fun UpcomingSummaryPreview() {
    UpcomingSummaryPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun UpcomingSummaryDarkPreview() {
    UpcomingSummaryPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun UpcomingSummaryGermanPreview() {
    UpcomingSummaryPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun UpcomingSummaryLargeFontPreview() {
    UpcomingSummaryPreviewContent(ThemeMode.Light)
}

@Composable
private fun UpcomingSummaryPreviewContent(themeMode: ThemeMode) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column {
                previewUpcomingPayments.months.forEach {
                    listOf(1f, 0.5f, 0f).forEach { expansion ->
                        UpcomingSummary(month = it, expansion = { expansion })
                    }
                }
            }
        }
    }
}
