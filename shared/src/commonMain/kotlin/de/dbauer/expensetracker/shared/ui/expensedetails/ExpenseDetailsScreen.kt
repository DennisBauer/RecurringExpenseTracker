package de.dbauer.expensetracker.shared.ui.expensedetails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import de.dbauer.expensetracker.shared.model.ExpensePayment
import de.dbauer.expensetracker.shared.model.ExpensePaymentCalculator
import de.dbauer.expensetracker.shared.ui.WindowWidth
import de.dbauer.expensetracker.shared.ui.currentWindowWidth
import de.dbauer.expensetracker.shared.ui.elements.CenteredContent
import de.dbauer.expensetracker.shared.ui.elements.CountdownRing
import de.dbauer.expensetracker.shared.ui.elements.OpenPaymentsCard
import de.dbauer.expensetracker.shared.ui.elements.PriceChangeHint
import de.dbauer.expensetracker.shared.ui.elements.ShrinkingText
import de.dbauer.expensetracker.shared.ui.elements.paymentTimeString
import de.dbauer.expensetracker.shared.ui.home.AssignedTag
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.DetailsPrice
import de.dbauer.expensetracker.shared.viewmodel.DetailsTotal
import de.dbauer.expensetracker.shared.viewmodel.ExpenseDetails
import de.dbauer.expensetracker.shared.viewmodel.ExpenseDetailsViewModel
import de.dbauer.expensetracker.shared.viewmodel.ExpenseShare
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.archive
import recurringexpensetracker.shared.generated.resources.delete
import recurringexpensetracker.shared.generated.resources.details_days_left
import recurringexpensetracker.shared.generated.resources.details_first_price
import recurringexpensetracker.shared.generated.resources.details_payments
import recurringexpensetracker.shared.generated.resources.edit
import recurringexpensetracker.shared.generated.resources.edit_expense_title
import recurringexpensetracker.shared.generated.resources.expense_duplicate
import recurringexpensetracker.shared.generated.resources.expense_more_options
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.home_summary_weekly
import recurringexpensetracker.shared.generated.resources.home_summary_yearly
import recurringexpensetracker.shared.generated.resources.price_change_add
import recurringexpensetracker.shared.generated.resources.price_change_edit
import recurringexpensetracker.shared.generated.resources.tags_show_more
import recurringexpensetracker.shared.generated.resources.top_app_bar_navigate_up_content_desc
import recurringexpensetracker.shared.generated.resources.unarchive

private const val COLLAPSED_PAYMENT_COUNT = 5

/** After the header, next payment, open payments, paid tiles, cost, price history and settings. */
private const val PAYMENTS_INDEX_WITH_OPEN_PAYMENTS = 7

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseDetailsScreen(
    expenseId: Int,
    canUseNotifications: Boolean,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onArchiveChange: (RecurringExpenseData) -> Unit,
    onDelete: (RecurringExpenseData) -> Unit,
    onPaymentChanged: () -> Unit,
    onSavePrice: (expenseId: Int, price: Float, startDate: LocalDate?, previousStartDate: LocalDate?) -> Unit,
    onDeletePriceChange: (expenseId: Int, change: PriceChange) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    windowWidth: WindowWidth = currentWindowWidth(),
    viewModel: ExpenseDetailsViewModel = koinViewModel { parametersOf(expenseId) },
) {
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel.isDeleted) {
        if (viewModel.isDeleted) currentOnClose()
    }
    val details = viewModel.details
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = details?.expense?.name.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.top_app_bar_navigate_up_content_desc),
                        )
                    }
                },
                actions = {
                    details?.expense?.let { expense ->
                        if (windowWidth.hasRail) EditAction(onClick = onEdit)
                        DetailsActions(
                            isArchived = expense.archivedDate != null,
                            onArchiveChange = { onArchiveChange(expense) },
                            onDuplicate = onDuplicate,
                            onDelete = { onDelete(expense) },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (!windowWidth.hasRail) {
                FloatingActionButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(Res.string.edit_expense_title),
                    )
                }
            }
        },
        modifier = modifier,
    ) { paddingValues ->
        if (details == null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(paddingValues).fillMaxSize()) {
                CircularProgressIndicator()
            }
        } else {
            ExpenseDetailsContent(
                details = details,
                canUseNotifications = canUseNotifications,
                hasEditButton = !windowWidth.hasRail,
                onEdit = onEdit,
                onPaidChange = { dateEpoch, isPaid -> viewModel.setPaid(dateEpoch, isPaid, onPaymentChanged) },
                onSavePrice = { price, startDate, previousStartDate ->
                    onSavePrice(expenseId, price, startDate, previousStartDate)
                },
                onDeletePriceChange = { onDeletePriceChange(expenseId, it) },
                modifier = Modifier.padding(paddingValues),
            )
        }
    }
}

/** Replaces the floating button in wide windows. */
@Composable
private fun EditAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Icon(imageVector = Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text = stringResource(Res.string.edit), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun DetailsActions(
    isArchived: Boolean,
    onArchiveChange: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(modifier = modifier) {
        IconButton(onClick = onArchiveChange) {
            Icon(
                imageVector = if (isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                contentDescription = stringResource(if (isArchived) Res.string.unarchive else Res.string.archive),
            )
        }
        Box {
            IconButton(onClick = { isMenuOpen = true }) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(Res.string.expense_more_options),
                )
            }
            DropdownMenu(
                expanded = isMenuOpen,
                onDismissRequest = { isMenuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text(text = stringResource(Res.string.expense_duplicate)) },
                    onClick = {
                        isMenuOpen = false
                        onDuplicate()
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = stringResource(Res.string.delete)) },
                    onClick = {
                        isMenuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun ExpenseDetailsContent(
    details: ExpenseDetails,
    canUseNotifications: Boolean,
    onEdit: () -> Unit,
    onPaidChange: (dateEpoch: Long, isPaid: Boolean) -> Unit,
    onSavePrice: (price: Float, startDate: LocalDate?, previousStartDate: LocalDate?) -> Unit,
    onDeletePriceChange: (PriceChange) -> Unit,
    modifier: Modifier = Modifier,
    hasEditButton: Boolean = true,
) {
    var showAllPayments by rememberSaveable { mutableStateOf(false) }
    var openPriceSheet by rememberSaveable { mutableStateOf<PriceSheet?>(null) }
    // The change that is edited, as the start of its day in UTC. It can't be a LocalDate to be saveable.
    var editedChangeEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    val payments = details.payments
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val cardModifier = Modifier.padding(bottom = 8.dp)
    CenteredContent(modifier = modifier) { sideSpace ->
        LazyColumn(
            state = listState,
            contentPadding =
                PaddingValues(
                    start = 16.dp + sideSpace,
                    end = 16.dp + sideSpace,
                    top = 8.dp,
                    // Keeps the last payments reachable below the edit button.
                    bottom = if (hasEditButton) 88.dp else 16.dp,
                ),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { DetailsHeader(details = details) }
            if (payments == null) {
                item(key = "no_first_payment") { NoFirstPaymentCard(onClick = onEdit, modifier = cardModifier) }
            } else {
                item(key = "next") {
                    NextPaymentCard(details = details, payments = payments, modifier = cardModifier)
                }
                if (payments.openCount > 0) {
                    item(key = "open") {
                        OpenPaymentsCard(
                            openCount = payments.openCount,
                            onClick = {
                                showAllPayments = true
                                scope.launch { listState.animateScrollToItem(PAYMENTS_INDEX_WITH_OPEN_PAYMENTS) }
                            },
                            modifier = cardModifier,
                        )
                    }
                }
                item(key = "paid") { PaidTiles(details = details, payments = payments, modifier = cardModifier) }
            }
            item(key = "cost") { CostCard(details = details, modifier = cardModifier) }
            item(key = "price_history") {
                PriceHistoryCard(
                    details = details,
                    onAdd = { openPriceSheet = PriceSheet.Add },
                    onEdit = { startDate ->
                        editedChangeEpoch = startDate?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()
                        openPriceSheet = if (startDate == null) PriceSheet.EditFirst else PriceSheet.EditChange
                    },
                    modifier = cardModifier,
                )
            }
            item(key = "settings") {
                SettingsCard(details = details, canUseNotifications = canUseNotifications, modifier = cardModifier)
            }
            if (payments != null && (payments.nextPayment != null || payments.payments.isNotEmpty())) {
                item(key = "payments") {
                    Text(
                        text = stringResource(Res.string.details_payments),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                val visiblePayments =
                    if (showAllPayments) payments.payments else payments.payments.take(COLLAPSED_PAYMENT_COUNT)
                val hasMore = visiblePayments.size < payments.payments.size
                val rows = listOfNotNull(payments.nextPayment) + visiblePayments
                itemsIndexed(
                    items = rows,
                    key = { _, payment -> "payment_${payment.date}" },
                ) { index, payment ->
                    PaymentRow(
                        payment = payment,
                        today = details.today,
                        requiresConfirmation = details.expense.requireManualConfirmation,
                        isFirst = index == 0,
                        isLast = index == rows.lastIndex && !hasMore,
                        onPaidChange = { onPaidChange(payment.dateEpoch, it) },
                    )
                }
                if (hasMore) {
                    item(key = "show_more") {
                        TextButton(
                            onClick = { showAllPayments = true },
                            modifier = Modifier.padding(start = 24.dp),
                        ) {
                            Text(text = stringResource(Res.string.tags_show_more))
                        }
                    }
                }
            }
        }
    }
    openPriceSheet?.let { sheet ->
        PriceSheetFor(
            sheet = sheet,
            details = details,
            editedChange =
                details.expense.priceHistory.changes.firstOrNull {
                    it.startDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() == editedChangeEpoch
                },
            onSavePrice = onSavePrice,
            onDeletePriceChange = onDeletePriceChange,
            onDismiss = { openPriceSheet = null },
        )
    }
}

/** What the sheet for a price is open for. */
private enum class PriceSheet { Add, EditFirst, EditChange }

@Composable
private fun PriceSheetFor(
    sheet: PriceSheet,
    details: ExpenseDetails,
    editedChange: PriceChange?,
    onSavePrice: (price: Float, startDate: LocalDate?, previousStartDate: LocalDate?) -> Unit,
    onDeletePriceChange: (PriceChange) -> Unit,
    onDismiss: () -> Unit,
) {
    val history = details.expense.priceHistory
    val currencyCode = details.expense.price.currencyCode
    // Not remembered, because a sync can add a price while the sheet is open.
    val startDates = history.changes.map { it.startDate }.toSet()
    when (sheet) {
        PriceSheet.Add -> {
            PriceChangeSheet(
                title = stringResource(Res.string.price_change_add),
                price = null,
                currencyCode = currencyCode,
                startDate = details.payments?.nextPayment?.date ?: details.today,
                onSave = { price, startDate -> onSavePrice(price, startDate, null) },
                onDelete = null,
                onDismiss = onDismiss,
                takenDates = startDates,
            )
        }

        PriceSheet.EditFirst -> {
            PriceChangeSheet(
                title = stringResource(Res.string.details_first_price),
                price = history.initialPrice,
                currencyCode = currencyCode,
                startDate = null,
                onSave = { price, _ -> onSavePrice(price, null, null) },
                onDelete = null,
                onDismiss = onDismiss,
            )
        }

        PriceSheet.EditChange -> {
            // Remembered, because the change is gone from the details while the sheet still closes.
            val change = remember { editedChange }
            if (change == null) {
                // A sync removed it.
                val currentOnDismiss by rememberUpdatedState(onDismiss)
                LaunchedEffect(Unit) { currentOnDismiss() }
            } else {
                PriceChangeSheet(
                    title = stringResource(Res.string.price_change_edit),
                    price = change.price,
                    currencyCode = currencyCode,
                    startDate = change.startDate,
                    onSave = { price, startDate -> onSavePrice(price, startDate, change.startDate) },
                    onDelete = { onDeletePriceChange(change) },
                    onDismiss = onDismiss,
                    takenDates = startDates - change.startDate,
                )
            }
        }
    }
}

@Composable
private fun DetailsHeader(
    details: ExpenseDetails,
    modifier: Modifier = Modifier,
) {
    val expense = details.expense
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().padding(bottom = 16.dp),
    ) {
        val nextPayment = details.payments?.nextPayment
        if (nextPayment == null) {
            HeaderPrice(details = details)
        } else {
            CountdownRing(progress = details.payments.nextPaymentProgress) {
                HeaderPrice(details = details)
                Text(
                    text = daysLeftString(details = details, nextPayment = nextPayment),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        expense.priceHistory.nextChangeAfter(details.today)?.let {
            PriceChangeHint(change = it, currencyCode = expense.price.currencyCode)
        }
        if (expense.description.isNotBlank()) {
            Text(
                text = expense.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (expense.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                expense.tags.forEach { AssignedTag(tag = it, onClick = {}) }
            }
        }
    }
}

@Composable
private fun HeaderPrice(
    details: ExpenseDetails,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        ShrinkingText(
            text = details.price.original.toCurrencyString(),
            style = MaterialTheme.typography.displaySmall,
        )
        details.price.converted?.let {
            Text(
                text = it.toCurrencyString(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(text = intervalString(details.expense), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun daysLeftString(
    details: ExpenseDetails,
    nextPayment: ExpensePayment,
): String {
    val daysLeft = DateTimeCalculator.getDaysFromUntil(details.today, nextPayment.date)
    return if (daysLeft > 1) {
        stringResource(Res.string.details_days_left, daysLeft)
    } else {
        paymentTimeString(
            remainingDays = daysLeft,
            requiresConfirmation = details.expense.requireManualConfirmation,
            isPaid = false,
        )
    }
}

@Composable
private fun intervalString(expense: RecurringExpenseData): String {
    val simpleInterval =
        when (expense.recurrence) {
            Recurrence.Daily -> null
            Recurrence.Weekly -> Res.string.home_summary_weekly
            Recurrence.Monthly -> Res.string.home_summary_monthly
            Recurrence.Yearly -> Res.string.home_summary_yearly
        }
    return if (expense.everyXRecurrence == 1 && simpleInterval != null) {
        stringResource(simpleInterval)
    } else {
        "/ ${expense.everyXRecurrence} ${stringResource(expense.recurrence.fullStringRes)}"
    }
}

@Preview
@Composable
private fun ExpenseDetailsPreview() {
    val today = LocalDate(2026, 12, 28)
    val price = CurrencyValue(9.99f, "USD")
    val expense =
        RecurringExpenseData(
            id = 1,
            name = "Netflix",
            description = "Premium",
            price = price,
            monthlyPrice = price,
            everyXRecurrence = 1,
            recurrence = Recurrence.Monthly,
            tags = listOf(Tag("Streaming", 0xFFFF7070, id = 1)),
            firstPayment = LocalDate(2026, 1, 15).atStartOfDayIn(TimeZone.UTC),
            endDate = LocalDate(2027, 12, 31).atStartOfDayIn(TimeZone.UTC),
            notifyForExpense = true,
            requireManualConfirmation = true,
        )
    val payments = ExpensePaymentCalculator.calculate(expense, emptySet(), today)
    val detailsPrice = DetailsPrice(price, CurrencyValue(9.2f, "EUR", isExchanged = true))
    val detailsTotal = DetailsTotal(CurrencyTotal(99.9, "USD"), CurrencyTotal(92.0, "EUR", isExchanged = true))
    ExpenseTrackerThemePreview {
        Surface(modifier = Modifier.fillMaxSize()) {
            ExpenseDetailsContent(
                details =
                    ExpenseDetails(
                        expense = expense,
                        today = today,
                        price = detailsPrice,
                        weeklyPrice = detailsPrice,
                        monthlyPrice = detailsPrice,
                        yearlyPrice = detailsPrice,
                        share = ExpenseShare(percent = 12f, isIncomplete = false),
                        payments = payments,
                        paidSum = detailsTotal,
                        remainingSum = detailsTotal,
                        reminderDays = listOf(1, 3),
                    ),
                canUseNotifications = true,
                onEdit = {},
                onPaidChange = { _, _ -> },
                onSavePrice = { _, _, _ -> },
                onDeletePriceChange = {},
            )
        }
    }
}
