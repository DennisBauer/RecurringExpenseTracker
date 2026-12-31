package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.ExpensePaymentCalculator
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.TagRingEntry
import de.dbauer.expensetracker.shared.model.TagShareCalculator
import de.dbauer.expensetracker.shared.model.currentDateFlow
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlin.time.Clock
import kotlin.time.Instant

/** What a row says about the payments of an expense. */
sealed interface HomePaymentInfo {
    /** @property remainingDays negative if the payment is overdue */
    data class Due(
        val remainingDays: Int,
        val requiresConfirmation: Boolean,
    ) : HomePaymentInfo {
        val isOverdue: Boolean
            get() = remainingDays < 0
    }

    data class Archived(val date: Instant) : HomePaymentInfo
}

/**
 * @property expense with the prices in the currency they are shown in
 * @property countsAs the part of the monthly price that belongs to the selected tag, or null if that is all of it
 * @property payment null if there is no payment to show
 */
data class HomeExpense(
    val expense: RecurringExpenseData,
    val countsAs: CurrencyValue?,
    val payment: HomePaymentInfo?,
)

class RecurringExpenseViewModel(
    private val expenseRepository: IExpenseRepository,
    private val exchangeRateProvider: IExchangeRateProvider,
    private val userPreferencesRepository: IUserPreferencesRepository,
    now: () -> Instant = { Clock.System.now() },
) : ViewModel() {
    /** @property monthlyCost in the default currency, or null if there is no exchange rate */
    private class LoadedExpense(
        val expense: RecurringExpenseData,
        val monthlyCost: CurrencyValue?,
        val payment: HomePaymentInfo?,
    )

    /** @property tagId null for the expenses without a tag */
    private data class TagSelection(val tagId: Int?)

    private var loadedExpenses = emptyList<LoadedExpense>()
    private var tagSelection: TagSelection? = null

    private val _filteredExpenses = mutableStateListOf<HomeExpense>()

    /** The expenses that match the selected tag and the search. */
    val filteredExpenses: List<HomeExpense>
        get() = _filteredExpenses

    /** True until the expenses were loaded for the first time. */
    var isLoading by mutableStateOf(true)
        private set

    /** False if there is nothing to show, even without the search. */
    var hasExpenses by mutableStateOf(false)
        private set

    /** The costs of all expenses per tag, regardless of the search. Empty if they can't be shown as a ring. */
    var ringEntries by mutableStateOf<List<TagRingEntry>>(emptyList())
        private set

    /** The tag the expenses are filtered by. It can also be a part of [TagRingEntry.Other]. */
    var selectedEntry by mutableStateOf<TagRingEntry.Single?>(null)
        private set

    /** True if the legend of the ring shows what the tags cost, instead of their percentages. */
    var showTagAmounts by mutableStateOf(false)
        private set

    private val tagAmountsMutex = Mutex()
    private var pendingTagAmountsSaves = 0

    private val defaultCurrency = userPreferencesRepository.defaultCurrency.get()
    private val showConvertedCurrency = userPreferencesRepository.showConvertedCurrency.get()

    private val _showArchived = MutableStateFlow(false)
    val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    var isFilterRowVisible by mutableStateOf(false)
        private set

    @OptIn(ExperimentalCoroutinesApi::class)
    private val expensesSource =
        _showArchived.flatMapLatest { archived ->
            if (archived) {
                expenseRepository.allArchivedRecurringExpensesByPrice
            } else {
                expenseRepository.allRecurringExpensesByPrice
            }
        }

    fun setShowArchived(value: Boolean) {
        _showArchived.value = value
    }

    fun onFilterRowVisibilityChange(visible: Boolean) {
        isFilterRowVisible = visible
        if (!visible && _showArchived.value) {
            _showArchived.value = false
        }
    }

    var currencyPrefix by mutableStateOf("")
        private set

    /** The currency the totals are calculated in. */
    var totalCurrencyCode by mutableStateOf("")
        private set

    /** True if at least one shown expense is missing in the totals because it has no exchange rate. */
    var hasUnconvertedExpenses by mutableStateOf(false)
        private set

    /** False if there are expenses, but none of them could be converted. */
    var isTotalAvailable by mutableStateOf(true)
        private set

    var searchQuery by mutableStateOf("")
        private set

    var filteredWeeklyExpense by mutableFloatStateOf(0f)
        private set
    var filteredMonthlyExpense by mutableFloatStateOf(0f)
        private set
    var filteredYearlyExpense by mutableFloatStateOf(0f)
        private set

    init {
        viewModelScope.launch {
            userPreferencesRepository.showTagAmounts.get().collect {
                // An older value must not replace the one of the last click.
                if (pendingTagAmountsSaves == 0) showTagAmounts = it
            }
        }
        viewModelScope.launch {
            combine(
                expensesSource,
                expenseRepository.paymentRecords,
                defaultCurrency,
                showConvertedCurrency,
                currentDateFlow(now),
            ) { expenses, paymentRecords, currency, isConverted, today ->
                val currencyCode = currency.ifBlank { getSystemCurrencyCode() }
                val loaded =
                    expenses
                        .map { load(it, paymentRecords[it.id].orEmpty(), currencyCode, isConverted, today) }
                        .sortedByDescending { it.expense.monthlyPrice.value }
                val tagShares = TagShareCalculator.calculate(expenses, currencyCode, exchangeRateProvider)
                // Only from here on, so that a click in the meantime doesn't mix old and new data.
                loadedExpenses = loaded
                ringEntries = tagShares.ringEntries
                totalCurrencyCode = currencyCode
                hasExpenses = expenses.isNotEmpty()
                updateFilteredExpenses()
                isLoading = false
            }.collect {}
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery = query
        updateFilteredExpenses()
    }

    /**
     * Shows only the expenses with this tag, or all again if it is already selected.
     *
     * @param tag null for the expenses without a tag
     */
    fun onTagClick(tag: Tag?) {
        val selection = TagSelection(tag?.id)
        tagSelection = selection.takeIf { it != tagSelection }
        updateFilteredExpenses()
    }

    /** Switches the legend between percentages and amounts. */
    fun onRingClick() {
        val showAmounts = !showTagAmounts
        // Not only after saving, so that a fast second click switches back.
        showTagAmounts = showAmounts
        pendingTagAmountsSaves++
        viewModelScope.launch {
            try {
                tagAmountsMutex.withLock { userPreferencesRepository.showTagAmounts.save(showAmounts) }
            } finally {
                pendingTagAmountsSaves--
            }
        }
    }

    fun clearTagSelection() {
        tagSelection = null
        updateFilteredExpenses()
    }

    private suspend fun load(
        expense: RecurringExpenseData,
        paidDates: Set<Long>,
        currencyCode: String,
        isConverted: Boolean,
        today: LocalDate,
    ): LoadedExpense {
        val monthlyCost = exchangeRateProvider.exchangeCurrencyValue(expense.monthlyPrice, currencyCode)
        val shownExpense =
            if (isConverted && expense.price.currencyCode != currencyCode) {
                val price = exchangeRateProvider.exchangeCurrencyValue(expense.price, currencyCode)
                expense.copy(
                    price = price ?: expense.price,
                    monthlyPrice = monthlyCost ?: expense.monthlyPrice,
                )
            } else {
                expense
            }
        return LoadedExpense(shownExpense, monthlyCost, getPaymentInfo(expense, paidDates, today))
    }

    private fun getPaymentInfo(
        expense: RecurringExpenseData,
        paidDates: Set<Long>,
        today: LocalDate,
    ): HomePaymentInfo? {
        expense.archivedDate?.let { return HomePaymentInfo.Archived(it) }

        val payments =
            ExpensePaymentCalculator.calculate(expense, paidDates, today, includeRemaining = false) ?: return null
        val isManual = expense.requireManualConfirmation
        val dueDate =
            if (isManual) {
                // The payments are sorted from new to old, and the oldest open one waits the longest.
                payments.payments.lastOrNull { !it.isPaid }?.date
            } else {
                // Already counts as paid, but is still the one to show until the day is over.
                payments.payments.firstOrNull { it.date == today }?.date
            } ?: payments.nextPayment?.date
        return dueDate?.let { HomePaymentInfo.Due(today.daysUntil(it), isManual) }
    }

    private fun updateFilteredExpenses() {
        val entry = tagSelection?.let { findEntry(it) }
        // Otherwise the filter would come back together with the tag.
        if (entry == null) tagSelection = null
        selectedEntry = entry

        val query = searchQuery.trim().lowercase()
        val filtered = loadedExpenses.filter { it.expense.hasTagOf(entry) && it.expense.matches(query) }
        _filteredExpenses.clear()
        _filteredExpenses.addAll(
            filtered.map {
                val shareCount = it.expense.getShareCount(entry)
                val monthlyPrice = it.expense.monthlyPrice
                HomeExpense(
                    expense = it.expense,
                    countsAs =
                        if (shareCount > 1) monthlyPrice.copy(value = monthlyPrice.value / shareCount) else null,
                    payment = it.payment,
                )
            },
        )
        updateTotals(filtered, entry)
    }

    private fun updateTotals(
        expenses: List<LoadedExpense>,
        entry: TagRingEntry.Single?,
    ) {
        val converted = expenses.filter { it.monthlyCost != null }
        val monthlyExpense =
            converted
                .sumOf { (it.monthlyCost?.value ?: 0f).toDouble() / it.expense.getShareCount(entry) }
                .toFloat()
        val isExchanged =
            converted.any {
                val monthlyPrice = it.expense.monthlyPrice
                monthlyPrice.isExchanged || monthlyPrice.currencyCode != totalCurrencyCode
            }
        currencyPrefix = if (isExchanged) "~" else ""
        hasUnconvertedExpenses = converted.size < expenses.size
        isTotalAvailable = expenses.isEmpty() || converted.isNotEmpty()
        filteredWeeklyExpense = monthlyExpense / (52 / 12f)
        filteredMonthlyExpense = monthlyExpense
        filteredYearlyExpense = monthlyExpense * 12
    }

    private fun findEntry(selection: TagSelection): TagRingEntry.Single? =
        ringEntries
            .flatMap {
                when (it) {
                    is TagRingEntry.Single -> listOf(it)
                    is TagRingEntry.Other -> it.entries
                }
            }.firstOrNull { it.tag?.id == selection.tagId }

    private fun RecurringExpenseData.hasTagOf(entry: TagRingEntry.Single?): Boolean =
        when {
            entry == null -> true
            entry.tag == null -> tags.isEmpty()
            else -> tags.any { it.id == entry.tag.id }
        }

    /** An expense is split evenly between its tags, but only if one of them is selected. */
    private fun RecurringExpenseData.getShareCount(entry: TagRingEntry.Single?): Int =
        if (entry == null) 1 else tags.size.coerceAtLeast(1)

    private fun RecurringExpenseData.matches(query: String): Boolean =
        query.isEmpty() ||
            name.lowercase().contains(query) ||
            description.lowercase().contains(query) ||
            tags.any { tag -> tag.title.lowercase().contains(query) }
}
