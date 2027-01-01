package de.dbauer.expensetracker.shared.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.systemTimeZone
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.elements.ExpenseCard
import de.dbauer.expensetracker.shared.ui.elements.HorizontalLazyRowWithGradient
import de.dbauer.expensetracker.shared.ui.elements.asText
import de.dbauer.expensetracker.shared.ui.elements.contentColorForCustomBackground
import de.dbauer.expensetracker.shared.ui.elements.openEntryColor
import de.dbauer.expensetracker.shared.ui.elements.paymentTimeString
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.HomeExpense
import de.dbauer.expensetracker.shared.viewmodel.HomePaymentInfo
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.details_archived_on
import recurringexpensetracker.shared.generated.resources.home_counts_as
import recurringexpensetracker.shared.generated.resources.ic_calendar_today
import recurringexpensetracker.shared.generated.resources.ic_warning_amber
import recurringexpensetracker.shared.generated.resources.tags_screen_title

@Composable
internal fun HomeExpenseCard(
    homeExpense: HomeExpense,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOpen: Boolean = false,
) {
    val expense = homeExpense.expense
    ExpenseCard(onClick = onClick, onLongClick = onLongClick, isOpen = isOpen, modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    ExpenseName(expense)
                    if (expense.description.isNotBlank()) {
                        DetailText(text = expense.description, maxLines = 2)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    ExpensePrices(homeExpense)
                }
            }
            if (expense.tags.isNotEmpty() || homeExpense.payment != null) {
                TagsAndPayment(
                    payment = homeExpense.payment,
                    isStacked = LocalDensity.current.fontScale > MAX_FONT_SCALE_SIDE_BY_SIDE,
                    tags = {
                        HorizontalLazyRowWithGradient(
                            gradientColor = gradientColor(isOpen),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(expense.tags, key = { it.id }) { TagLabel(it) }
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
internal fun HomeExpenseGridCard(
    homeExpense: HomeExpense,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOpen: Boolean = false,
) {
    val expense = homeExpense.expense
    ExpenseCard(onClick = onClick, onLongClick = onLongClick, isOpen = isOpen, modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            ExpenseName(expense)
            if (expense.description.isNotBlank()) {
                DetailText(text = expense.description, maxLines = 2)
            }
            ExpensePrices(homeExpense)
            if (expense.tags.isNotEmpty() || homeExpense.payment != null) {
                val tagNames =
                    stringResource(Res.string.tags_screen_title) + ": " + expense.tags.joinToString { it.title }
                TagsAndPayment(
                    payment = homeExpense.payment,
                    // These texts are too long for a narrow card.
                    isStacked =
                        homeExpense.payment is HomePaymentInfo.Archived ||
                            homeExpense.payment.isOverdue() ||
                            LocalDensity.current.fontScale > MAX_FONT_SCALE_SIDE_BY_SIDE,
                    hasCalendarIcon = false,
                    tags = {
                        if (expense.tags.isNotEmpty()) {
                            HorizontalAssignedTagColorsList(
                                tags = expense.tags,
                                gradientColor = gradientColor(isOpen),
                                modifier = Modifier.clearAndSetSemantics { contentDescription = tagNames },
                            )
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** The background of the card */
@Composable
private fun gradientColor(isOpen: Boolean): Color =
    if (isOpen) openEntryColor else MaterialTheme.colorScheme.surfaceContainerHighest

/** Large texts would leave no space for the tags in the same line. */
private const val MAX_FONT_SCALE_SIDE_BY_SIDE = 1.3f

@Composable
private fun TagsAndPayment(
    payment: HomePaymentInfo?,
    isStacked: Boolean,
    tags: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    hasCalendarIcon: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) { tags() }
            if (payment != null && !isStacked) PaymentText(payment, hasCalendarIcon)
        }
        if (payment != null && isStacked) PaymentText(payment, hasCalendarIcon)
    }
}

private fun HomePaymentInfo?.isOverdue() = this is HomePaymentInfo.Due && isOverdue

@Composable
private fun PaymentText(
    payment: HomePaymentInfo,
    hasCalendarIcon: Boolean,
    modifier: Modifier = Modifier,
) {
    val isOverdue = payment.isOverdue()
    val text =
        when (payment) {
            is HomePaymentInfo.Due -> {
                paymentTimeString(
                    remainingDays = payment.remainingDays,
                    requiresConfirmation = payment.requiresConfirmation,
                    isPaid = false,
                )
            }

            is HomePaymentInfo.Archived -> {
                val date = payment.date.toLocalDateTime(systemTimeZone()).date
                stringResource(Res.string.details_archived_on, date.asText())
            }
        }
    val errorColor = MaterialTheme.colorScheme.error
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        if (isOverdue || hasCalendarIcon) {
            Icon(
                painter =
                    painterResource(
                        if (isOverdue) Res.drawable.ic_warning_amber else Res.drawable.ic_calendar_today,
                    ),
                contentDescription = null,
                tint = if (isOverdue) errorColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isOverdue) FontWeight.Medium else null,
            color = if (isOverdue) errorColor else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ExpenseName(
    expense: RecurringExpenseData,
    modifier: Modifier = Modifier,
) {
    Text(
        text = expense.name,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun ExpensePrices(homeExpense: HomeExpense) {
    val expense = homeExpense.expense
    Text(text = expense.monthlyPrice.toCurrencyString(), style = MaterialTheme.typography.titleLarge)
    if (expense.recurrence != Recurrence.Monthly || expense.everyXRecurrence != 1) {
        DetailText(
            text =
                "${expense.price.toCurrencyString()} / ${expense.everyXRecurrence} " +
                    stringResource(expense.recurrence.shortStringRes),
        )
    }
    homeExpense.countsAs?.let {
        DetailText(text = stringResource(Res.string.home_counts_as, it.toCurrencyString()))
    }
}

@Composable
private fun DetailText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Smaller than a chip, because it can't be clicked. */
@Composable
private fun TagLabel(
    tag: Tag,
    modifier: Modifier = Modifier,
) {
    val color = Color(tag.color)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .heightIn(min = 24.dp)
                .background(color, MaterialTheme.shapes.small)
                .padding(horizontal = 10.dp),
    ) {
        Text(
            text = tag.title,
            style = MaterialTheme.typography.labelMedium,
            color = contentColorForCustomBackground(color),
            maxLines = 1,
        )
    }
}

@Preview
@Composable
private fun HomeExpenseCardPreview() {
    HomeExpenseCardPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun HomeExpenseCardDarkPreview() {
    HomeExpenseCardPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun HomeExpenseCardGermanPreview() {
    HomeExpenseCardPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun HomeExpenseCardLargeFontPreview() {
    HomeExpenseCardPreviewContent(ThemeMode.Light)
}

@Composable
private fun HomeExpenseCardPreviewContent(themeMode: ThemeMode) {
    val phone = Tag("Phone", 0xFF22D3EE, id = 1)
    val streaming = Tag("Streaming", 0xFFF87171, id = 2)
    val expense =
        RecurringExpenseData(
            id = 1,
            name = "Mobile Phone",
            description = "",
            price = CurrencyValue(419.88f, "USD"),
            monthlyPrice = CurrencyValue(34.99f, "USD"),
            everyXRecurrence = 1,
            recurrence = Recurrence.Yearly,
            tags = listOf(phone, streaming),
            firstPayment = null,
            notifyForExpense = false,
        )
    val expenses =
        listOf(
            HomeExpense(expense, CurrencyValue(17.5f, "USD"), HomePaymentInfo.Due(-3, true)),
            HomeExpense(expense.copy(tags = emptyList()), null, HomePaymentInfo.Due(13, false)),
        )
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                expenses.forEachIndexed { index, it ->
                    HomeExpenseCard(homeExpense = it, onClick = {}, onLongClick = {}, isOpen = index == 0)
                    HomeExpenseGridCard(
                        homeExpense = it,
                        onClick = {},
                        onLongClick = {},
                        isOpen = index == 0,
                        modifier = Modifier.width(186.dp),
                    )
                }
            }
        }
    }
}
