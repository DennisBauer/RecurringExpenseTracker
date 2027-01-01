package de.dbauer.expensetracker.shared.ui.upcomingexpenses

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.data.UpcomingPaymentData
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.currentWindowWidth
import de.dbauer.expensetracker.shared.ui.elements.CenteredContent
import de.dbauer.expensetracker.shared.ui.elements.OpenPaymentsCard
import de.dbauer.expensetracker.shared.ui.elements.SecondaryText
import de.dbauer.expensetracker.shared.ui.elements.SegmentRing
import de.dbauer.expensetracker.shared.ui.elements.centeredContent
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.PaymentsSum
import de.dbauer.expensetracker.shared.viewmodel.UpcomingMonth
import de.dbauer.expensetracker.shared.viewmodel.UpcomingPayments
import de.dbauer.expensetracker.shared.viewmodel.UpcomingPaymentsViewModel
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.ic_calendar_today
import recurringexpensetracker.shared.generated.resources.summary_missing_exchange_rate
import recurringexpensetracker.shared.generated.resources.upcoming_empty_month
import recurringexpensetracker.shared.generated.resources.upcoming_empty_title
import recurringexpensetracker.shared.generated.resources.upcoming_paid_sum
import recurringexpensetracker.shared.generated.resources.upcoming_placeholder_title

/**
 * @param listState null while the payments are loading
 * @param openExpenseId the expense that is shown beside the list
 */
@Composable
internal fun UpcomingPaymentsScreen(
    listState: UpcomingListState?,
    onExpenseClick: (expenseId: Int) -> Unit,
    onExpenseLongClick: (expenseId: Int) -> Unit,
    updateWidget: () -> Unit,
    modifier: Modifier = Modifier,
    openExpenseId: Int? = null,
    upcomingPaymentsViewModel: UpcomingPaymentsViewModel = koinViewModel<UpcomingPaymentsViewModel>(),
) {
    when {
        listState == null -> {
            Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
                CircularProgressIndicator()
            }
        }

        listState.items.isEmpty() -> {
            NoUpcomingPayments(modifier = modifier)
        }

        else -> {
            UpcomingTimeline(
                state = listState,
                openExpenseId = openExpenseId,
                onClickItem = { expenseId ->
                    upcomingPaymentsViewModel.onExpenseWithIdClicked(expenseId) {
                        onExpenseClick(expenseId)
                    }
                },
                onLongClickItem = onExpenseLongClick,
                onPaidChange = { payment, isPaid ->
                    if (isPaid) {
                        upcomingPaymentsViewModel.markAsPaid(payment.id, payment.paymentDateEpoch, updateWidget)
                    } else {
                        upcomingPaymentsViewModel.markAsUnpaid(payment.id, payment.paymentDateEpoch, updateWidget)
                    }
                },
                modifier = modifier,
            )
        }
    }
}

private enum class TimelineSlot { FullMeasure, SlimMeasure, Content }

/** Windows with less space than this for the rows only get the slim summary. */
private val minRowsHeight = 240.dp

/** Keeps the last row reachable below the add button, which is on the rail in wide windows. */
private val minBottomSpace
    @Composable get() = if (currentWindowWidth().hasRail) 16.dp else 88.dp

@Composable
private fun UpcomingTimeline(
    state: UpcomingListState,
    openExpenseId: Int?,
    onClickItem: (Int) -> Unit,
    onLongClickItem: (Int) -> Unit,
    onPaidChange: (UpcomingPaymentData, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val startMonth = state.items[state.startIndex].month
    // The heights have to be known before the first layout of the list, otherwise it would jump.
    SubcomposeLayout(modifier = modifier.fillMaxSize().clipToBounds()) { constraints ->
        val summaryConstraints = Constraints(maxWidth = constraints.maxWidth)
        val slimHeight =
            subcompose(TimelineSlot.SlimMeasure) {
                SlimLayout(month = startMonth, modifier = Modifier.centeredContent())
            }.maxOf { it.measure(summaryConstraints).height }
        val fullHeight =
            subcompose(TimelineSlot.FullMeasure) {
                UpcomingSummary(
                    month = startMonth,
                    expansion = { 1f },
                    modifier = Modifier.centeredContent().clearAndSetSemantics {},
                )
            }.maxOf { it.measure(summaryConstraints).height }
        val hasSpace = constraints.maxHeight - fullHeight >= minRowsHeight.roundToPx()
        state.slimHeight = slimHeight
        state.fullHeight = if (hasSpace) fullHeight else slimHeight

        val content =
            subcompose(TimelineSlot.Content) {
                Box {
                    TimelineRows(
                        state = state,
                        openExpenseId = openExpenseId,
                        onClickItem = onClickItem,
                        onLongClickItem = onLongClickItem,
                        onPaidChange = onPaidChange,
                    )
                    CollapsingSummary(state = state)
                }
            }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            content.forEach { it.place(0, 0) }
        }
    }
}

@Composable
private fun CollapsingSummary(
    state: UpcomingListState,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(state) {
        snapshotFlow {
            listOf(
                state.lazyListState.layoutInfo,
                state.lazyListState.isScrollInProgress,
                state.fullHeight,
                state.slimHeight,
            )
        }.collect { state.updateIsInPast() }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.lazyListState.isScrollInProgress }
            // In its own coroutine, because the next touch cancels it.
            .collect { isScrolling -> if (!isScrolling) launch { state.settle() } }
    }
    LaunchedEffect(state.items) {
        // The oldest month can disappear when its last open payment is paid.
        state.settleAtTop()
    }
    val pastFraction by animateFloatAsState(if (state.isInPast) 1f else 0f)
    val height by remember(state) { derivedStateOf { state.getSummaryHeight(pastFraction) } }
    val month by remember(state) { derivedStateOf { state.getTopMonth(state.getSummaryHeight(pastFraction)) } }
    // 1 for the full summary, 0 for the slim one
    val expansion by remember(state) {
        derivedStateOf {
            val collapsibleHeight = state.fullHeight - state.slimHeight
            if (collapsibleHeight > 0) {
                (state.getSummaryHeight(pastFraction) - state.slimHeight).toFloat() / collapsibleHeight
            } else {
                0f
            }
        }
    }
    val shownMonth = month ?: return
    val fullColor = MaterialTheme.colorScheme.surface
    val slimColor = MaterialTheme.colorScheme.surfaceContainer
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(placeable.width, height) { placeable.place(0, 0) }
                }.clipToBounds()
                .drawBehind { drawRect(lerp(slimColor, fullColor, expansion)) }
                // Otherwise the list could not be scrolled from here, and taps would reach the rows behind.
                .scrollable(state.lazyListState, Orientation.Vertical, reverseDirection = true),
    ) {
        UpcomingSummary(
            month = shownMonth,
            expansion = { expansion },
            modifier = Modifier.unboundedHeight().centeredContent(),
        )
    }
}

/** Keeps the size of the content while the space for it shrinks. */
private fun Modifier.unboundedHeight() =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(placeable.width, constraints.constrainHeight(placeable.height)) { placeable.place(0, 0) }
    }

private fun Constraints.constrainHeight(height: Int) = height.coerceIn(minHeight, maxHeight)

@Composable
private fun TimelineRows(
    state: UpcomingListState,
    openExpenseId: Int?,
    onClickItem: (Int) -> Unit,
    onLongClickItem: (Int) -> Unit,
    onPaidChange: (UpcomingPaymentData, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val items = state.items
    // Unknown until the end of the list was visible, then all the space is filled to be on the safe side.
    var missingHeight by remember(state) { mutableStateOf<Int?>(null) }
    LaunchedEffect(state) {
        snapshotFlow { state.getMissingHeight(fillerIndex = state.items.size) }
            .collect { if (it != null) missingHeight = it }
    }
    CenteredContent(modifier = modifier) { sideSpace ->
        LazyColumn(
            state = state.lazyListState,
            contentPadding =
                PaddingValues(
                    start = sideSpace,
                    end = sideSpace,
                    top = with(density) { state.fullHeight.toDp() },
                ),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(items = items, key = { it.key }, contentType = { it::class }) { item ->
                when (item) {
                    is UpcomingListItem.EarlierOverdue -> {
                        OpenPaymentsCard(
                            openCount = item.count,
                            onClick = { scope.launch { state.scrollToOldestOverdue() } },
                            pointsUp = true,
                            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 8.dp),
                        )
                    }

                    is UpcomingListItem.Header -> {
                        MonthHeader(month = item.month)
                    }

                    is UpcomingListItem.EmptyMonth -> {
                        Text(
                            text = stringResource(Res.string.upcoming_empty_month),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }

                    is UpcomingListItem.Payment -> {
                        UpcomingPaymentRow(
                            payment = item.payment,
                            isFirst = item.isFirst,
                            isLast = item.isLast,
                            isOpen = item.payment.id == openExpenseId,
                            onClick = { onClickItem(item.payment.id) },
                            onLongClick = { onLongClickItem(item.payment.id) },
                            onPaidChange = { onPaidChange(item.payment, it) },
                        )
                    }
                }
            }
            item(key = "filler") {
                val fillerModifier =
                    missingHeight?.let { Modifier.height(maxOf(with(density) { it.toDp() }, minBottomSpace)) }
                        ?: Modifier.fillParentMaxHeight()
                Spacer(modifier = fillerModifier)
            }
        }
    }
}

@Composable
private fun MonthHeader(
    month: UpcomingMonth,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.titleMedium
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 4.dp)
                .semantics(mergeDescendants = true) { heading() },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text = month.title, style = style, modifier = Modifier.weight(1f))
            Text(
                text =
                    if (month.isPast) {
                        stringResource(Res.string.upcoming_paid_sum, month.paid.text)
                    } else {
                        month.toPay.text
                    },
                style = style,
            )
        }
        if (month.isIncomplete) SecondaryText(text = stringResource(Res.string.summary_missing_exchange_rate))
    }
}

@Composable
private fun NoUpcomingPayments(modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 72.dp, bottom = minBottomSpace),
    ) {
        SegmentRing(
            segments = emptyList(),
            contentDescription = stringResource(Res.string.upcoming_empty_title),
            size = 232.dp,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_calendar_today),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(64.dp),
            )
        }
        Text(
            text = stringResource(Res.string.upcoming_placeholder_title),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp),
        )
    }
}

/** Three months around December 28, 2026, for the previews. */
internal val previewUpcomingPayments: UpcomingPayments =
    run {
        fun sum(value: Double) = PaymentsSum(value, "$$value", isIncomplete = false)

        fun payment(
            id: Int,
            name: String,
            date: LocalDate,
            remainingDays: Int,
            isPaid: Boolean = false,
            isManual: Boolean = true,
        ) = UpcomingPaymentData(
            id = id,
            name = name,
            price = CurrencyValue(17.99f, "USD"),
            nextPaymentRemainingDays = remainingDays,
            nextPaymentDate = "",
            tags = listOf(0xFF22D3EE, 0xFFF87171, 0xFF4ADE80).take(id).map { Tag("Tag", it, id = it.toInt()) },
            requiresConfirmation = isManual,
            isPaid = isPaid,
            paymentDateEpoch = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
        )
        UpcomingPayments(
            listOf(
                UpcomingMonth(
                    firstDay = LocalDate(2026, 11, 1),
                    title = "November 2026",
                    isPast = true,
                    openPayments = listOf(payment(1, "Mobile Phone", LocalDate(2026, 11, 10), -48)),
                    paidPayments =
                        listOf(payment(3, "Subscription", LocalDate(2026, 11, 30), -28, isManual = false)),
                    paid = sum(17.99),
                    overdue = sum(17.99),
                    upcoming = sum(0.0),
                    toPay = sum(17.99),
                ),
                UpcomingMonth(
                    firstDay = LocalDate(2026, 12, 1),
                    title = "December 2026",
                    isPast = false,
                    openPayments =
                        listOf(
                            payment(1, "Mobile Phone", LocalDate(2026, 12, 10), -18),
                            payment(
                                3,
                                "Another long subscription name",
                                LocalDate(2026, 12, 30),
                                2,
                                isManual = false,
                            ),
                        ),
                    paidPayments = listOf(payment(2, "Netflix", LocalDate(2026, 12, 1), -27, isPaid = true)),
                    paid = sum(17.99),
                    overdue = sum(17.99),
                    upcoming = sum(17.99),
                    toPay = sum(35.98),
                ),
            ),
        )
    }

@Preview
@Composable
private fun UpcomingPaymentsPreview() {
    UpcomingPaymentsPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun UpcomingPaymentsDarkPreview() {
    UpcomingPaymentsPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun UpcomingPaymentsGermanPreview() {
    UpcomingPaymentsPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun UpcomingPaymentsLargeFontPreview() {
    UpcomingPaymentsPreviewContent(ThemeMode.Light)
}

@Composable
private fun UpcomingPaymentsPreviewContent(themeMode: ThemeMode) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface(modifier = Modifier.fillMaxSize()) {
            UpcomingTimeline(
                state = rememberUpcomingListState(previewUpcomingPayments),
                openExpenseId = 1,
                onClickItem = {},
                onLongClickItem = {},
                onPaidChange = { _, _ -> },
            )
        }
    }
}

@Preview
@Composable
private fun NoUpcomingPaymentsPreview() {
    ExpenseTrackerThemePreview {
        Surface {
            NoUpcomingPayments()
        }
    }
}
