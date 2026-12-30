package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import kotlin.math.PI

private const val START_ANGLE = -90f
private const val MAX_OPEN_SWEEP_ANGLE = 346f
private val ringWidth = 14.dp
private val segmentGap = 4.dp

/** Fills up until the next payment. The content says the same as text. */
@Composable
internal fun CountdownRing(
    progress: Float,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val progressColor = MaterialTheme.colorScheme.primary
    RingLayout(
        size = 232.dp,
        drawRing = {
            drawRingCircle(trackColor)
            if (progress > 0) {
                // The round ends would close the ring too early, so a gap is kept until the due day.
                val sweepAngle = if (progress < 1) minOf(360 * progress, MAX_OPEN_SWEEP_ANGLE) else 360f
                drawRingArc(progressColor, RingArc(START_ANGLE, sweepAngle), StrokeCap.Round)
            }
        },
        modifier = modifier,
        content = content,
    )
}

/** A part of a [SegmentRing]. Without a positive [value] it is not visible. */
internal data class RingSegment(
    val value: Double,
    val color: Color,
)

/** @property gap between the segments, and also the length of the smallest one */
internal data class RingStyle(
    val lineWidth: Dp = ringWidth,
    val gap: Dp = segmentGap,
)

/**
 * Shows how a sum is divided. An empty ring is drawn if there is nothing to show.
 *
 * @param contentDescription says what the segments mean, because the colors alone don't
 * @param style read while drawing, so that it can be animated
 */
@Composable
internal fun SegmentRing(
    segments: List<RingSegment>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    style: () -> RingStyle = { RingStyle() },
    content: @Composable ColumnScope.() -> Unit,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    RingLayout(
        size = size,
        drawRing = {
            val (lineWidth, gap) = style()
            val degreesPerPixel = 360 / (2 * PI.toFloat() * ringRadius(lineWidth))
            val arcs =
                calculateRingArcs(
                    values = segments.map { it.value },
                    gapAngle = gap.toPx() * degreesPerPixel,
                    minSweepAngle = gap.toPx() * degreesPerPixel,
                )
            if (arcs.all { it == null }) drawRingCircle(trackColor, lineWidth)
            arcs.forEachIndexed { index, arc ->
                if (arc != null) drawRingArc(segments[index].color, arc, StrokeCap.Butt, lineWidth)
            }
        },
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        content = content,
    )
}

/** Angles in degrees, clockwise from the right. */
internal data class RingArc(
    val startAngle: Float,
    val sweepAngle: Float,
)

/**
 * Divides a ring that starts at the top. Values too small for [minSweepAngle] get it anyway, and the larger
 * ones share what is left.
 *
 * @return the arc of each value, or null if the value is not positive
 */
internal fun calculateRingArcs(
    values: List<Double>,
    gapAngle: Float,
    minSweepAngle: Float,
): List<RingArc?> {
    val visibleValues = values.filter { it > 0 }
    if (visibleValues.size == 1) {
        return values.map { if (it > 0) RingArc(START_ANGLE, 360f) else null }
    }
    // With very many values there is not enough space for the wanted angles.
    val evenSlot = 360.0 / visibleValues.size.coerceAtLeast(1)
    val minSlot = minOf((gapAngle + minSweepAngle).toDouble(), evenSlot)
    val gap = minOf(gapAngle.toDouble(), minSlot / 2)

    // Every enlarged value leaves less space for the others, which can make the next one too small.
    var sharedAngle = 360.0
    var sharedSum = visibleValues.sum()
    val sortedValues = visibleValues.sorted()
    val smallestShared =
        sortedValues.firstOrNull { value ->
            val isLargeEnough = value / sharedSum * sharedAngle >= minSlot
            if (!isLargeEnough) {
                sharedAngle -= minSlot
                sharedSum -= value
            }
            isLargeEnough
        }

    var slotStart = START_ANGLE.toDouble()
    return values.map { value ->
        if (value <= 0) return@map null
        val isShared = smallestShared != null && value >= smallestShared
        val slot = if (isShared) value / sharedSum * sharedAngle else minSlot
        val arc = RingArc((slotStart + gap / 2).toFloat(), (slot - gap).toFloat())
        slotStart += slot
        arc
    }
}

@Composable
private fun RingLayout(
    size: Dp,
    drawRing: DrawScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Grows with the font size, so that the text still fits.
    val scaledSize = size * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            modifier
                .size(scaledSize)
                .drawBehind(drawRing)
                .padding(ringWidth + 14.dp),
        content = content,
    )
}

/** To the middle of the line. */
private fun DrawScope.ringRadius(lineWidth: Dp): Float = (size.minDimension - lineWidth.toPx()) / 2

private fun DrawScope.drawRingCircle(
    color: Color,
    lineWidth: Dp = ringWidth,
) {
    drawCircle(color = color, radius = ringRadius(lineWidth), style = Stroke(width = lineWidth.toPx()))
}

private fun DrawScope.drawRingArc(
    color: Color,
    arc: RingArc,
    cap: StrokeCap,
    lineWidth: Dp = ringWidth,
) {
    val width = lineWidth.toPx()
    drawArc(
        color = color,
        startAngle = arc.startAngle,
        sweepAngle = arc.sweepAngle,
        useCenter = false,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        style = Stroke(width = width, cap = cap),
    )
}

@Preview
@Composable
private fun SegmentRingPreview() {
    SegmentRingPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun SegmentRingDarkPreview() {
    SegmentRingPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun SegmentRingGermanPreview() {
    SegmentRingPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun SegmentRingLargeFontPreview() {
    SegmentRingPreviewContent(ThemeMode.Light)
}

@Composable
private fun SegmentRingPreviewContent(themeMode: ThemeMode) {
    val previews =
        listOf(
            listOf(800.0 to 0xFF2563EB, 45.0 to 0xFFB99470, 34.99 to 0xFF22D3EE, 56.98 to 0xFF71787E),
            listOf(1000.0 to 0xFF2563EB, 1.0 to 0xFFB99470, 1.0 to 0xFF22D3EE),
            listOf(34.99 to 0xFF22D3EE),
            emptyList(),
        )
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(16.dp)) {
                previews.forEach { segments ->
                    SegmentRing(
                        segments = segments.map { (value, color) -> RingSegment(value, Color(color)) },
                        contentDescription = "",
                    ) {
                        ShrinkingText(
                            text = CurrencyTotal(segments.sumOf { it.first }, "USD").toCurrencyString(),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(text = stringResource(Res.string.home_summary_monthly))
                    }
                }
            }
        }
    }
}
