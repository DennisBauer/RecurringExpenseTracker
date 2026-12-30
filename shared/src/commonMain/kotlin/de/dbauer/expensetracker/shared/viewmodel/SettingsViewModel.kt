package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.model.Currency
import de.dbauer.expensetracker.shared.model.CurrencyProvider
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.sync.ISyncService
import de.dbauer.expensetracker.shared.ui.DefaultTab
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.UpcomingHorizon
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val currencyProvider: CurrencyProvider,
    private val userPreferencesRepository: IUserPreferencesRepository,
    private val exchangeRateProvider: IExchangeRateProvider,
    private val syncService: ISyncService,
    expenseRepository: IExpenseRepository,
) : ViewModel() {
    var showThemeSelectionDialog by mutableStateOf(false)
        private set
    var selectedThemeMode = userPreferencesRepository.themeMode.get().map { ThemeMode.fromInt(it) }
        private set
    var showDefaultTabSelectionDialog by mutableStateOf(false)
        private set
    var selectedDefaultTab = userPreferencesRepository.defaultTab.get().map { DefaultTab.fromInt(it) }
        private set
    private val _availableCurrencies = mutableStateListOf<Currency>()
    val availableCurrencies: List<Currency>
        get() = _availableCurrencies
    var selectedCurrencyName: String by mutableStateOf("")
        private set
    var selectedCurrencyCode: String by mutableStateOf("")
        private set
    var exchangeRateLastUpdate by mutableStateOf("--")
        private set
    val showConvertedCurrency = userPreferencesRepository.showConvertedCurrency
    val upcomingPaymentNotification = userPreferencesRepository.upcomingPaymentNotification
    var upcomingPaymentNotificationTime = userPreferencesRepository.upcomingPaymentNotificationTime
    var upcomingPaymentNotificationTimePickerDialog by mutableStateOf(false)
        private set
    var upcomingPaymentNotificationDaysAdvance = userPreferencesRepository.upcomingPaymentNotificationDaysAdvance
    var upcomingPaymentNotificationDaysAdvanceDialog by mutableStateOf(false)
        private set
    var showUpcomingHorizonSelectionDialog by mutableStateOf(false)
        private set
    var selectedUpcomingHorizon =
        userPreferencesRepository.upcomingPaymentHorizonMonths.get().map { UpcomingHorizon.fromMonths(it) }
        private set

    val tagCount = expenseRepository.allTags.map { it.size }

    var currencySearchQuery by mutableStateOf("")
        private set

    val filteredCurrencies: List<Currency>
        get() =
            if (currencySearchQuery.isBlank()) {
                _availableCurrencies
            } else {
                val query = currencySearchQuery.lowercase()
                _availableCurrencies.filter { currency ->
                    currency.name.lowercase().contains(query) ||
                        currency.code.lowercase().contains(query) ||
                        currency.symbol.lowercase().contains(query)
                }
            }

    init {
        viewModelScope.launch {
            val currenciesList = currencyProvider.retrieveCurrencies()
            _availableCurrencies.addAll(currenciesList.sortedBy { it.name })

            exchangeRateLastUpdate = exchangeRateProvider.getLastUpdateInfo()
            userPreferencesRepository.defaultCurrency.get().collect { defaultCurrency ->
                currenciesList.firstOrNull { it.code == defaultCurrency }?.let { currency ->
                    selectedCurrencyName = "${currency.name} (${currency.symbol})"
                    selectedCurrencyCode = currency.code
                } ?: run {
                    selectedCurrencyName = ""
                    selectedCurrencyCode = ""
                }
            }
        }
    }

    fun onClickThemeSelection() {
        showThemeSelectionDialog = true
    }

    fun onDismissThemeSelectionDialog() {
        showThemeSelectionDialog = false
    }

    fun onSelectTheme(themeMode: ThemeMode) {
        viewModelScope.launch {
            userPreferencesRepository.themeMode.save(themeMode.value)
            onDismissThemeSelectionDialog()
        }
    }

    fun onClickDefaultTabSelection() {
        showDefaultTabSelectionDialog = true
    }

    fun onDismissDefaultTabSelectionDialog() {
        showDefaultTabSelectionDialog = false
    }

    fun onSelectDefaultTab(defaultTab: DefaultTab) {
        viewModelScope.launch {
            userPreferencesRepository.defaultTab.save(defaultTab.value)
            onDismissDefaultTabSelectionDialog()
        }
    }

    fun onCurrencySelected(currency: Currency?) {
        viewModelScope.launch {
            // The screen closes right after the selection, which must not stop saving it.
            withContext(NonCancellable) {
                syncService.beforeDefaultCurrencyChange()
                userPreferencesRepository.defaultCurrency.save(currency?.code ?: "")
            }
        }
    }

    fun onShowConvertedCurrency(convertExpenses: Boolean) {
        viewModelScope.launch {
            showConvertedCurrency.save(convertExpenses)
        }
    }

    fun onUpcomingPaymentNotification(enabled: Boolean) {
        viewModelScope.launch {
            upcomingPaymentNotification.save(enabled)
        }
    }

    fun onUpcomingPaymentNotificationTimeSelection() {
        upcomingPaymentNotificationTimePickerDialog = true
    }

    fun onDismissUpcomingPaymentNotificationTimePickerDialog() {
        upcomingPaymentNotificationTimePickerDialog = false
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun onConfirmUpcomingPaymentNotificationTimePickerDialog(timePickerState: TimePickerState) {
        viewModelScope.launch {
            userPreferencesRepository.upcomingPaymentNotificationTime.save(
                timePickerState.toMinutes(),
            )
        }
        upcomingPaymentNotificationTimePickerDialog = false
    }

    fun onUpcomingPaymentNotificationDaysAdvanceSelection() {
        upcomingPaymentNotificationDaysAdvanceDialog = true
    }

    fun onDismissUpcomingPaymentNotificationDaysAdvanceDialog() {
        upcomingPaymentNotificationDaysAdvanceDialog = false
    }

    fun onConfirmUpcomingPaymentNotificationDaysAdvanceDialog(days: Int) {
        viewModelScope.launch {
            userPreferencesRepository.upcomingPaymentNotificationDaysAdvance.save(days)
        }
        upcomingPaymentNotificationDaysAdvanceDialog = false
    }

    fun onClickUpcomingHorizonSelection() {
        showUpcomingHorizonSelectionDialog = true
    }

    fun onDismissUpcomingHorizonSelectionDialog() {
        showUpcomingHorizonSelectionDialog = false
    }

    fun onSelectUpcomingHorizon(horizon: UpcomingHorizon) {
        viewModelScope.launch {
            userPreferencesRepository.upcomingPaymentHorizonMonths.save(horizon.months)
            onDismissUpcomingHorizonSelectionDialog()
        }
    }

    fun onCurrencySearchQueryChange(query: String) {
        currencySearchQuery = query
    }

    fun clearCurrencySearch() {
        currencySearchQuery = ""
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun TimePickerState.toMinutes(): Int {
    return (hour * 60) + minute
}
