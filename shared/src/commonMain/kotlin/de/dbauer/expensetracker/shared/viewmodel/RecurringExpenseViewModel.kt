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
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

class RecurringExpenseViewModel(
    private val expenseRepository: IExpenseRepository,
    private val exchangeRateProvider: IExchangeRateProvider,
    userPreferencesRepository: IUserPreferencesRepository,
) : ViewModel() {
    private val recurringExpenseData = mutableStateListOf<RecurringExpenseData>()

    private val _filteredRecurringExpenseData = mutableStateListOf<RecurringExpenseData>()
    val filteredRecurringExpenseData: List<RecurringExpenseData>
        get() = _filteredRecurringExpenseData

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
            expensesSource.collect { recurringExpenses ->
                onDatabaseUpdated(recurringExpenses)
            }
        }
        viewModelScope.launch {
            defaultCurrency.collect {
                if (recurringExpenseData.isNotEmpty()) {
                    onDatabaseUpdated(expensesSource.first())
                } else {
                    totalCurrencyCode = getDefaultCurrencyCode()
                }
            }
        }
        viewModelScope.launch {
            showConvertedCurrency.collect {
                if (recurringExpenseData.isNotEmpty()) {
                    onDatabaseUpdated(expensesSource.first())
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery = query
        viewModelScope.launch {
            updateFilteredData()
        }
    }

    private suspend fun onDatabaseUpdated(recurringExpenses: List<RecurringExpenseData>) {
        recurringExpenseData.clear()
        val defaultCurrency = getDefaultCurrencyCode()
        recurringExpenses.forEach {
            var expense = it
            if (expense.price.currencyCode != defaultCurrency) {
                val newPrice = expense.price.currencyValueBasedOnSetting()
                val newMonthlyPrice = expense.monthlyPrice.currencyValueBasedOnSetting()
                expense =
                    expense.copy(
                        price = newPrice,
                        monthlyPrice = newMonthlyPrice,
                    )
            }
            recurringExpenseData.add(expense)
        }
        recurringExpenseData.sortByDescending { it.monthlyPrice.value }
        updateFilteredData()
    }

    private suspend fun CurrencyValue.currencyValueBasedOnSetting(): CurrencyValue {
        return if (showConvertedCurrency.first()) {
            exchangeRateProvider.exchangeCurrencyValue(this, getDefaultCurrencyCode()) ?: this
        } else {
            this
        }
    }

    private suspend fun getDefaultCurrencyCode(): String {
        return defaultCurrency.first().ifBlank { getSystemCurrencyCode() }
    }

    private suspend fun updateFilteredData() {
        _filteredRecurringExpenseData.clear()
        val query = searchQuery.trim().lowercase()
        val filtered =
            if (query.isEmpty()) {
                recurringExpenseData.toList()
            } else {
                recurringExpenseData.filter { expense ->
                    expense.name.lowercase().contains(query) ||
                        expense.description.lowercase().contains(query) ||
                        expense.tags.any { tag -> tag.title.lowercase().contains(query) }
                }
            }
        _filteredRecurringExpenseData.addAll(filtered)

        val currencyCode = getDefaultCurrencyCode()
        var price = 0f
        var convertedCount = 0
        var atLeastOneWasExchanged = false
        filtered.forEach {
            val monthlyPrice = it.monthlyPrice
            exchangeRateProvider.exchangeCurrencyValue(monthlyPrice, currencyCode)?.let { exchanged ->
                price += exchanged.value
                convertedCount++
                if (monthlyPrice.isExchanged || monthlyPrice.currencyCode != currencyCode) {
                    atLeastOneWasExchanged = true
                }
            }
        }
        totalCurrencyCode = currencyCode
        currencyPrefix = if (atLeastOneWasExchanged) "~" else ""
        hasUnconvertedExpenses = convertedCount < filtered.size
        isTotalAvailable = filtered.isEmpty() || convertedCount > 0
        filteredWeeklyExpense = (price / (52 / 12f))
        filteredMonthlyExpense = price
        filteredYearlyExpense = (price * 12)
    }
}
