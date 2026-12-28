package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.ExpensePaymentCalculator
import de.dbauer.expensetracker.shared.model.ExpensePayments
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.currentDateFlow
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** @property converted the value in the default currency, or null if it is the same or there is no exchange rate */
data class DetailsPrice(
    val original: CurrencyValue,
    val converted: CurrencyValue?,
)

/** @property converted see [DetailsPrice.converted] */
data class DetailsTotal(
    val original: CurrencyTotal,
    val converted: CurrencyTotal?,
)

/**
 * @property percent the share of this expense in the monthly cost of all active expenses
 * @property isIncomplete true if expenses are missing in the comparison, because they have no exchange rate
 */
data class ExpenseShare(
    val percent: Float,
    val isIncomplete: Boolean,
)

/**
 * @property payments null if the expense has no first payment date
 * @property reminderDays days before the payment, empty if there are no reminders
 */
data class ExpenseDetails(
    val expense: RecurringExpenseData,
    val today: LocalDate,
    val price: DetailsPrice,
    val weeklyPrice: DetailsPrice,
    val monthlyPrice: DetailsPrice,
    val yearlyPrice: DetailsPrice,
    val share: ExpenseShare?,
    val payments: ExpensePayments?,
    val paidSum: DetailsTotal?,
    val remainingSum: DetailsTotal?,
    val reminderDays: List<Int>,
)

class ExpenseDetailsViewModel(
    private val expenseId: Int,
    private val expenseRepository: IExpenseRepository,
    private val exchangeRateProvider: IExchangeRateProvider,
    userPreferencesRepository: IUserPreferencesRepository,
    now: () -> Instant = { Clock.System.now() },
) : ViewModel() {
    /** Null until the expense is loaded. */
    var details by mutableStateOf<ExpenseDetails?>(null)
        private set

    /** True if the expense was deleted, also by a sync. */
    var isDeleted by mutableStateOf(false)
        private set

    private data class Settings(
        val currencyCode: String,
        val defaultReminderDays: Int?,
    )

    init {
        val settings =
            combine(
                userPreferencesRepository.defaultCurrency.get(),
                userPreferencesRepository.upcomingPaymentNotification.get(),
                userPreferencesRepository.upcomingPaymentNotificationDaysAdvance.get(),
            ) { currency, areNotificationsEnabled, daysAdvance ->
                Settings(
                    currencyCode = currency.ifBlank { getSystemCurrencyCode() },
                    defaultReminderDays = daysAdvance.takeIf { areNotificationsEnabled },
                )
            }
        viewModelScope.launch {
            combine(
                expenseRepository.observeRecurringExpense(expenseId),
                expenseRepository.paymentRecords,
                expenseRepository.allRecurringExpenses,
                settings,
                currentDateFlow(now),
            ) { expense, paymentRecords, activeExpenses, currentSettings, today ->
                expense?.let {
                    createDetails(it, paymentRecords[it.id].orEmpty(), activeExpenses, currentSettings, today)
                }
            }.collect {
                // The last details stay visible while the screen closes.
                if (it != null) details = it
                isDeleted = it == null
            }
        }
    }

    fun setPaid(
        paymentDateEpoch: Long,
        isPaid: Boolean,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            if (isPaid) {
                expenseRepository.markAsPaid(expenseId, paymentDateEpoch)
            } else {
                expenseRepository.markAsUnpaid(expenseId, paymentDateEpoch)
            }
            onSaved()
        }
    }

    private suspend fun createDetails(
        expense: RecurringExpenseData,
        paidDates: Set<Long>,
        activeExpenses: List<RecurringExpenseData>,
        settings: Settings,
        today: LocalDate,
    ): ExpenseDetails {
        val currencyCode = settings.currencyCode
        val payments = ExpensePaymentCalculator.calculate(expense, paidDates, today)
        val monthly = expense.monthlyPrice
        return ExpenseDetails(
            expense = expense,
            today = today,
            price = expense.price.toDetailsPrice(currencyCode),
            weeklyPrice = monthly.copy(value = monthly.value / (52 / 12f)).toDetailsPrice(currencyCode),
            monthlyPrice = monthly.toDetailsPrice(currencyCode),
            yearlyPrice = monthly.copy(value = monthly.value * 12).toDetailsPrice(currencyCode),
            share = calculateShare(expense, activeExpenses, currencyCode),
            payments = payments,
            paidSum = payments?.paid?.sum?.toDetailsTotal(currencyCode),
            remainingSum = payments?.remaining?.sum?.toDetailsTotal(currencyCode),
            reminderDays =
                when {
                    settings.defaultReminderDays == null || !expense.notifyForExpense -> emptyList()
                    expense.reminders.isEmpty() -> listOf(settings.defaultReminderDays)
                    else -> expense.reminders.map { it.daysBeforePayment }.sorted()
                },
        )
    }

    private suspend fun calculateShare(
        expense: RecurringExpenseData,
        activeExpenses: List<RecurringExpenseData>,
        currencyCode: String,
    ): ExpenseShare? {
        if (expense.archivedDate != null) return null
        val own = exchangeRateProvider.exchangeCurrencyValue(expense.monthlyPrice, currencyCode) ?: return null
        val prices =
            activeExpenses.map {
                exchangeRateProvider.exchangeCurrencyValue(it.monthlyPrice, currencyCode)
            }
        val total = prices.sumOf { it?.value?.toDouble() ?: 0.0 }
        val percent = (own.value / total * 100).toFloat()
        // Prices can be negative, which makes a share meaningless.
        if (total <= 0 || percent !in 0f..100.01f) return null
        return ExpenseShare(percent = percent, isIncomplete = prices.any { it == null })
    }

    private suspend fun CurrencyValue.toDetailsPrice(defaultCurrencyCode: String) =
        DetailsPrice(
            original = this,
            converted =
                if (currencyCode == defaultCurrencyCode) {
                    null
                } else {
                    exchangeRateProvider.exchangeCurrencyValue(this, defaultCurrencyCode)
                },
        )

    private suspend fun CurrencyTotal.toDetailsTotal(defaultCurrencyCode: String): DetailsTotal {
        val rate =
            if (currencyCode == defaultCurrencyCode) {
                null
            } else {
                exchangeRateProvider.exchangeCurrencyValue(CurrencyValue(1f, currencyCode), defaultCurrencyCode)
            }
        return DetailsTotal(
            original = this,
            converted = rate?.let { CurrencyTotal(value * it.value, it.currencyCode, it.isExchanged) },
        )
    }
}
