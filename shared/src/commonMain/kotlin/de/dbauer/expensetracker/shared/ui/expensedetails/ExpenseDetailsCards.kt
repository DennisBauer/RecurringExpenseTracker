package de.dbauer.expensetracker.shared.ui.expensedetails

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import de.dbauer.expensetracker.shared.model.ExpensePayment
import de.dbauer.expensetracker.shared.model.ExpensePayments
import de.dbauer.expensetracker.shared.toCurrencyString
import de.dbauer.expensetracker.shared.toLocaleString
import de.dbauer.expensetracker.shared.ui.elements.asText
import de.dbauer.expensetracker.shared.ui.elements.paymentTimeString
import de.dbauer.expensetracker.shared.viewmodel.DetailsPrice
import de.dbauer.expensetracker.shared.viewmodel.ExpenseDetails
import de.dbauer.expensetracker.shared.viewmodel.ExpenseShare
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.details_archived_on
import recurringexpensetracker.shared.generated.resources.details_current_price_hint
import recurringexpensetracker.shared.generated.resources.details_end_date
import recurringexpensetracker.shared.generated.resources.details_first_payment_on
import recurringexpensetracker.shared.generated.resources.details_first_price
import recurringexpensetracker.shared.generated.resources.details_manual_confirmation
import recurringexpensetracker.shared.generated.resources.details_next_payment
import recurringexpensetracker.shared.generated.resources.details_no_first_payment
import recurringexpensetracker.shared.generated.resources.details_no_next_payment
import recurringexpensetracker.shared.generated.resources.details_open_payments
import recurringexpensetracker.shared.generated.resources.details_paid_so_far
import recurringexpensetracker.shared.generated.resources.details_paying_since
import recurringexpensetracker.shared.generated.resources.details_payment_count
import recurringexpensetracker.shared.generated.resources.details_price_history
import recurringexpensetracker.shared.generated.resources.details_price_scheduled
import recurringexpensetracker.shared.generated.resources.details_remaining
import recurringexpensetracker.shared.generated.resources.details_reminders
import recurringexpensetracker.shared.generated.resources.details_share
import recurringexpensetracker.shared.generated.resources.edit_expense_notification_days_before_payment
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_summary_weekly
import recurringexpensetracker.shared.generated.resources.home_summary_yearly
import recurringexpensetracker.shared.generated.resources.price_change_add
import recurringexpensetracker.shared.generated.resources.price_change_from
import recurringexpensetracker.shared.generated.resources.summary_missing_exchange_rate
import recurringexpensetracker.shared.generated.resources.sync_off
import recurringexpensetracker.shared.generated.resources.sync_password_on
import recurringexpensetracker.shared.generated.resources.upcoming_mark_as_paid
import recurringexpensetracker.shared.generated.resources.upcoming_mark_as_unpaid
import kotlin.math.roundToInt

@Composable
internal fun NoFirstPaymentCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.details_no_first_payment),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
internal fun NextPaymentCard(
    details: ExpenseDetails,
    payments: ExpensePayments,
    modifier: Modifier = Modifier,
) {
    val archivedDate = details.expense.archivedDate
    val nextPayment = payments.nextPayment
    val colors =
        if (nextPayment == null) {
            CardDefaults.cardColors()
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        }
    IconCard(icon = Icons.Outlined.CalendarToday, colors = colors, modifier = modifier) {
        Text(
            text =
                when {
                    archivedDate != null -> {
                        stringResource(
                            Res.string.details_archived_on,
                            archivedDate.toLocalDateTime(TimeZone.currentSystemDefault()).date.asText(),
                        )
                    }

                    nextPayment == null -> {
                        stringResource(Res.string.details_no_next_payment)
                    }

                    else -> {
                        stringResource(Res.string.details_next_payment)
                    }
                },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        nextPayment?.let {
            Text(text = it.date.asText(), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun OpenPaymentsCard(
    openCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconCard(
        icon = Icons.Outlined.WarningAmber,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = modifier,
        onClick = onClick,
    ) {
        Text(
            text = stringResource(Res.string.details_open_payments, openCount),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(imageVector = Icons.Rounded.KeyboardArrowDown, contentDescription = null)
    }
}

@Composable
internal fun PaidTiles(
    details: ExpenseDetails,
    payments: ExpensePayments,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
    ) {
        val tileModifier = Modifier.weight(1f).fillMaxHeight()
        details.paidSum?.let { paidSum ->
            Tile(
                icon = Icons.Outlined.AccountBalanceWallet,
                label = stringResource(Res.string.details_paid_so_far),
                value = paidSum.original.toCurrencyString(),
                modifier = tileModifier,
            ) {
                paidSum.converted?.let { SecondaryText(text = it.toCurrencyString()) }
                if (payments.paid.count > 0 &&
                    details.expense.priceHistory.changes
                        .isEmpty()
                ) {
                    SecondaryText(text = stringResource(Res.string.details_current_price_hint))
                }
            }
        }
        Tile(
            icon = Icons.Outlined.Schedule,
            label =
                stringResource(
                    if (payments.firstPayment > details.today) {
                        Res.string.details_first_payment_on
                    } else {
                        Res.string.details_paying_since
                    },
                ),
            value = payments.firstPayment.asText(),
            modifier = tileModifier,
        ) {
            SecondaryText(text = stringResource(Res.string.details_payment_count, payments.paid.count))
        }
    }
}

@Composable
internal fun CostCard(
    details: ExpenseDetails,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val columnModifier = Modifier.weight(1f)
                CostColumn(stringResource(Res.string.home_summary_weekly), details.weeklyPrice, columnModifier)
                CostColumn(stringResource(Res.string.home_summary_monthly), details.monthlyPrice, columnModifier)
                CostColumn(stringResource(Res.string.home_summary_yearly), details.yearlyPrice, columnModifier)
            }
            details.share?.let { share ->
                ShareBar(fraction = share.percent / 100, modifier = Modifier.padding(top = 8.dp))
                SecondaryText(text = stringResource(Res.string.details_share, share.percentText()))
                if (share.isIncomplete) {
                    SecondaryText(text = stringResource(Res.string.summary_missing_exchange_rate))
                }
            }
        }
    }
}

@Composable
private fun CostColumn(
    label: String,
    price: DetailsPrice,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        ShrinkingText(text = price.original.toCurrencyString(), style = MaterialTheme.typography.titleMedium)
        price.converted?.let { SecondaryText(text = it.toCurrencyString()) }
        SecondaryText(text = label)
    }
}

/** The text below says the same, so it has no description. */
@Composable
private fun ShareBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier =
                Modifier
                    // Stays a visible dot for a very small share.
                    .widthIn(min = 12.dp)
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
    }
}

private fun ExpenseShare.percentText(): String {
    val rounded = percent.roundToInt()
    return if (rounded == 0 && percent > 0) "<1%" else "$rounded%"
}

/** @param onEdit gets the start date of the tapped price, which is null for the first price */
@Composable
internal fun PriceHistoryCard(
    details: ExpenseDetails,
    onAdd: () -> Unit,
    onEdit: (startDate: LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val history = details.expense.priceHistory
    val currencyCode = details.expense.price.currencyCode
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.details_price_history),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onAdd) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(Res.string.price_change_add),
                    )
                }
            }
            history.changes.asReversed().forEach { change ->
                PriceRow(
                    label = stringResource(Res.string.price_change_from, change.startDate.asText()),
                    price = change.price.toCurrencyString(currencyCode),
                    onClick = { onEdit(change.startDate) },
                    hint =
                        if (change.startDate > details.today) {
                            stringResource(Res.string.details_price_scheduled)
                        } else {
                            null
                        },
                )
            }
            PriceRow(
                label = stringResource(Res.string.details_first_price),
                price = history.initialPrice.toCurrencyString(currencyCode),
                onClick = { onEdit(null) },
            )
        }
    }
}

@Composable
private fun PriceRow(
    label: String,
    price: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            hint?.let { SecondaryText(text = it) }
        }
        Text(text = price, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun SettingsCard(
    details: ExpenseDetails,
    canUseNotifications: Boolean,
    modifier: Modifier = Modifier,
) {
    val on = stringResource(Res.string.sync_password_on)
    val off = stringResource(Res.string.sync_off)
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            details.expense.endDate?.let { endDate ->
                val remaining = details.payments?.remaining
                val remainingSum = details.remainingSum
                SettingsRow(
                    icon = Icons.Outlined.Flag,
                    label = stringResource(Res.string.details_end_date),
                    value = endDate.toLocaleString(),
                    hint =
                        if (remaining != null && remainingSum != null) {
                            val sum =
                                listOfNotNull(remainingSum.original, remainingSum.converted)
                                    .joinToString(" / ") { it.toCurrencyString() }
                            stringResource(Res.string.details_remaining, remaining.count, sum)
                        } else {
                            null
                        },
                )
            }
            if (canUseNotifications) {
                SettingsRow(
                    icon = Icons.Outlined.Notifications,
                    label = stringResource(Res.string.details_reminders),
                    value =
                        if (details.reminderDays.isEmpty()) {
                            off
                        } else {
                            stringResource(
                                Res.string.edit_expense_notification_days_before_payment,
                                details.reminderDays.joinToString(),
                            )
                        },
                )
            }
            SettingsRow(
                icon = Icons.Outlined.CheckCircle,
                label = stringResource(Res.string.details_manual_confirmation),
                value = if (details.expense.requireManualConfirmation) on else off,
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            hint?.let { SecondaryText(text = it) }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 160.dp),
        )
    }
}

/** One payment of the timeline. The line connects it with the rows above and below. */
@Composable
internal fun PaymentRow(
    payment: ExpensePayment,
    today: LocalDate,
    requiresConfirmation: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onPaidChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOverdue = !payment.isPaid && payment.date < today
    val color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).height(IntrinsicSize.Min),
    ) {
        TimelineMarker(color = color, isFilled = payment.isPaid, isFirst = isFirst, isLast = isLast)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 4.dp)) {
            Text(text = payment.date.asText(), style = MaterialTheme.typography.bodyLarge)
            Text(
                text =
                    paymentTimeString(
                        remainingDays = DateTimeCalculator.getDaysFromUntil(today, payment.date),
                        requiresConfirmation = requiresConfirmation,
                        isPaid = payment.isPaid,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = if (isOverdue) color else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(text = payment.price.toCurrencyString(), style = MaterialTheme.typography.titleMedium)
        if (requiresConfirmation) {
            IconButton(onClick = { onPaidChange(!payment.isPaid) }) {
                Icon(
                    imageVector =
                        if (payment.isPaid) {
                            Icons.AutoMirrored.Rounded.Undo
                        } else {
                            Icons.Rounded.CheckCircleOutline
                        },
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

@Composable
private fun TimelineMarker(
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

@Composable
private fun IconCard(
    icon: ImageVector,
    colors: CardColors,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Card(colors = colors, modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null)
            content()
        }
    }
}

@Composable
private fun Tile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ShrinkingText(text = value, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

/** Shrinks long amounts instead of breaking them into two lines. */
@Composable
internal fun ShrinkingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = style,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
        modifier = modifier,
    )
}

@Composable
private fun SecondaryText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
