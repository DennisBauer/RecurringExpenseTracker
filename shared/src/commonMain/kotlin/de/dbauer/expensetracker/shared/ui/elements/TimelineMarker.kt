package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun TimelineMarker(
    color: Color,
    isFilled: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier.width(24.dp).fillMaxHeight()) {
        val radius = 8.dp.toPx()
        val stroke = 3.dp.toPx()
        val lineWidth = 2.dp.toPx()
        if (!isFirst) {
            drawLine(lineColor, Offset(center.x, 0f), Offset(center.x, center.y - radius), lineWidth)
        }
        if (!isLast) {
            drawLine(lineColor, Offset(center.x, center.y + radius), Offset(center.x, size.height), lineWidth)
        }
        if (isFilled) {
            drawCircle(color = color, radius = radius)
        } else {
            drawCircle(color = color, radius = radius - stroke / 2, style = Stroke(width = stroke))
        }
    }
}
