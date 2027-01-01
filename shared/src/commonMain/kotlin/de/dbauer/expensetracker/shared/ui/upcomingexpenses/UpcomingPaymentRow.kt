package de.dbauer.expensetracker.shared.ui.upcomingexpenses

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.conditional
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.data.UpcomingPaymentData
import de.dbauer.expensetracker.shared.toDayMonthString
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.elements.TimelineMarker
import de.dbauer.expensetracker.shared.ui.elements.markedAsOpen
import de.dbauer.expensetracker.shared.ui.elements.openEntryColor
import de.dbauer.expensetracker.shared.ui.elements.paymentTimeString
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.expense_more_options
import recurringexpensetracker.shared.generated.resources.ic_check_circle
import recurringexpensetracker.shared.generated.resources.ic_undo
import recurringexpensetracker.shared.generated.resources.tags_screen_title
import recurringexpensetracker.shared.generated.resources.upcoming_mark_as_paid
import recurringexpensetracker.shared.generated.resources.upcoming_mark_as_unpaid
import kotlin.time.Instant

/**
 * One payment of the timeline. The line connects it with the rows above and below.
 *
 * @param isOpen if its expense is shown beside the list
 */
@Composable
internal fun UpcomingPaymentRow(
    payment: UpcomingPaymentData,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPaidChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isOpen: Boolean = false,
) {
    val openColor = openEntryColor
    val color = if (payment.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClickLabel = stringResource(Res.string.expense_more_options),
                    onLongClick = onLongClick,
                    onClick = onClick,
                ).markedAsOpen(isOpen)
                .conditional(isOpen) {
                    Modifier.drawBehind {
                        val inset = 8.dp.toPx()
                        drawRoundRect(
                            color = openColor,
                            topLeft = Offset(inset, 0f),
                            size = Size(size.width - inset * 2, size.height),
                            cornerRadius = CornerRadius(12.dp.toPx()),
                        )
                    }
                }.padding(start = 16.dp, end = 4.dp)
                .heightIn(min = 64.dp)
                .height(IntrinsicSize.Min),
    ) {
        TimelineMarker(color = color, isFilled = payment.countsAsPaid, isFirst = isFirst, isLast = isLast)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = payment.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (payment.tags.isNotEmpty()) TagDots(tags = payment.tags)
            }
            DateText(payment = payment)
        }
        Text(text = payment.price.toCurrencyString(), style = MaterialTheme.typography.titleMedium)
        // Also there without a button, so that all prices are below each other.
        Box(modifier = Modifier.size(48.dp)) {
            if (payment.requiresConfirmation) {
                IconButton(onClick = { onPaidChange(!payment.isPaid) }) {
                    Icon(
                        painter =
                            painterResource(
                                if (payment.isPaid) {
                                    Res.drawable.ic_undo
                                } else {
                                    Res.drawable.ic_check_circle
                                },
                            ),
                        contentDescription =
                            stringResource(
                                if (payment.isPaid) {
                                    Res.string.upcoming_mark_as_unpaid
                                } else {
                                    Res.string.upcoming_mark_as_paid
                                },
                            ),
                        tint = color,
                    )
                }
            }
        }
    }
}

@Composable
private fun DateText(
    payment: UpcomingPaymentData,
    modifier: Modifier = Modifier,
) {
    val date =
        remember(payment.paymentDateEpoch) {
            Instant
                .fromEpochMilliseconds(payment.paymentDateEpoch)
                .toLocalDateTime(TimeZone.UTC)
                .date
                .toDayMonthString()
        }
    val time =
        paymentTimeString(
            remainingDays = payment.nextPaymentRemainingDays,
            requiresConfirmation = payment.requiresConfirmation,
            isPaid = payment.isPaid,
        )
    val timeStyle =
        if (payment.isOverdue) {
            SpanStyle(color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
        } else {
            SpanStyle()
        }
    Text(
        text =
            buildAnnotatedString {
                append("$date · ")
                withStyle(timeStyle) { append(time) }
            },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun TagDots(
    tags: List<Tag>,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.tags_screen_title) + ": " + tags.joinToString { it.title }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        tags.take(MAX_TAG_DOTS).forEach { tag ->
            Box(modifier = Modifier.size(10.dp).background(Color(tag.color), CircleShape))
        }
    }
}

/** More would leave no space for the name. */
private const val MAX_TAG_DOTS = 5

@Preview
@Composable
private fun UpcomingPaymentRowPreview() {
    UpcomingPaymentRowPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun UpcomingPaymentRowDarkPreview() {
    UpcomingPaymentRowPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun UpcomingPaymentRowGermanPreview() {
    UpcomingPaymentRowPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun UpcomingPaymentRowLargeFontPreview() {
    UpcomingPaymentRowPreviewContent(ThemeMode.Light)
}

@Composable
private fun UpcomingPaymentRowPreviewContent(themeMode: ThemeMode) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column {
                previewUpcomingPayments.toListItems().filterIsInstance<UpcomingListItem.Payment>().forEach {
                    UpcomingPaymentRow(
                        payment = it.payment,
                        isFirst = it.isFirst,
                        isLast = it.isLast,
                        isOpen = it.payment.id == 1,
                        onClick = {},
                        onLongClick = {},
                        onPaidChange = {},
                    )
                }
            }
        }
    }
}
