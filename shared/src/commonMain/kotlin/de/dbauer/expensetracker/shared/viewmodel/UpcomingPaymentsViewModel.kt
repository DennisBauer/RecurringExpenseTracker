package de.dbauer.expensetracker.shared.viewmodel

import Constants
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.UpcomingPaymentData
import de.dbauer.expensetracker.shared.ioDispatcher
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.UpcomingPaymentsExpander
import de.dbauer.expensetracker.shared.model.currentDateFlow
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import de.dbauer.expensetracker.shared.toCurrencyString
import de.dbauer.expensetracker.shared.toMonthYearStringUTC
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * A sum in the default currency.
 *
 * @property value the part of the sum that could be converted
 * @property isIncomplete true if payments are missing because they have no exchange rate
 */
data class PaymentsSum(
    val value: Double,
    val text: String,
    val isIncomplete: Boolean,
)

/**
 * @property isPast true for the months before the current one
 * @property openPayments the overdue and upcoming ones, sorted by date
 * @property paidPayments sorted by date. Months that are only shown because of their overdue payments leave them out,
 * but [paid] still includes them.
 * @property toPay [overdue] and [upcoming] together
 */
data class UpcomingMonth(
    val firstDay: LocalDate,
    val title: String,
    val isPast: Boolean,
    val openPayments: List<UpcomingPaymentData>,
    val paidPayments: List<UpcomingPaymentData>,
    val paid: PaymentsSum,
    val overdue: PaymentsSum,
    val upcoming: PaymentsSum,
    val toPay: PaymentsSum,
)

/** @property months from old to new, each month once. Contains the current month unless it is empty. */
data class UpcomingPayments(val months: List<UpcomingMonth>) {
    /** The overdue payments of the months before the current one, from old to new. */
    val earlierOverduePayments: List<UpcomingPaymentData> =
        months.filter { it.isPast }.flatMap { month -> month.openPayments.filter { it.isOverdue } }
}

class UpcomingPaymentsViewModel(
    private val expenseRepository: IExpenseRepository,
    private val exchangeRateProvider: IExchangeRateProvider,
    userPreferencesRepository: IUserPreferencesRepository,
    now: () -> Instant = { Clock.System.now() },
) : ViewModel() {
    private val _upcomingPayments = MutableStateFlow<UpcomingPayments?>(null)

    /** Null until the payments were loaded for the first time. */
    val upcomingPayments: StateFlow<UpcomingPayments?> = _upcomingPayments.asStateFlow()

    private val defaultCurrency = userPreferencesRepository.defaultCurrency.get()

    init {
        viewModelScope.launch {
            combine(
                expenseRepository.allRecurringExpensesByPrice,
                userPreferencesRepository.upcomingPaymentHorizonMonths.get(),
                currentDateFlow(now),
                expenseRepository.paymentRecords,
                defaultCurrency,
            ) { expenses, horizonMonths, today, _, _ ->
                UpcomingPayments(
                    createUpcomingPaymentData(
                        recurringExpenses = expenses,
                        from = today,
                        until = today.plus(DatePeriod(months = horizonMonths)),
                        pastMonths = PAST_MONTHS_COUNT,
                    ),
                )
            }.collect { _upcomingPayments.value = it }
        }
    }

    fun onExpenseWithIdClicked(
        expenseId: Int,
        onItemClicked: (RecurringExpenseData) -> Unit,
    ) {
        viewModelScope.launch {
            expenseRepository.getRecurringExpenseById(expenseId)?.let { recurringExpense ->
                onItemClicked(recurringExpense)
            }
        }
    }

    fun markAsPaid(
        expenseId: Int,
        paymentDateEpoch: Long,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            expenseRepository.markAsPaid(expenseId, paymentDateEpoch)
            onSaved()
        }
    }

    fun markAsUnpaid(
        expenseId: Int,
        paymentDateEpoch: Long,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            expenseRepository.markAsUnpaid(expenseId, paymentDateEpoch)
            onSaved()
        }
    }

    /**
     * Lists the payments from [pastMonths] before the month of [from] until the month before [until]. Even older months
     * are only included if they have overdue payments, and only with those.
     *
     * @return empty if there are no payments at all
     */
    suspend fun createUpcomingPaymentData(
        recurringExpenses: List<RecurringExpenseData>,
        from: LocalDate,
        until: LocalDate,
        pastMonths: Int = 0,
    ): List<UpcomingMonth> =
        withContext(ioDispatcher) {
            val currentMonth = from.firstDayOfMonth()
            val pastStart = currentMonth.minus(DatePeriod(months = pastMonths))
            val end = until.firstDayOfMonth()
            if (currentMonth >= end) return@withContext emptyList()

            val paidDatesByExpenseId =
                recurringExpenses
                    .filter { it.requireManualConfirmation }
                    .associate { it.id to expenseRepository.getPaymentRecordsForExpense(it.id).toSet() }
            val oldestOpenDay =
                recurringExpenses
                    .filter { it.requireManualConfirmation }
                    .mapNotNull { it.getFirstOpenDayBefore(pastStart, paidDatesByExpenseId[it.id].orEmpty()) }
                    .minOrNull()
            val start = oldestOpenDay?.firstDayOfMonth() ?: pastStart
            val schedule =
                UpcomingPaymentsExpander.computePaymentSchedule(
                    recurringExpenses = recurringExpenses,
                    rangeStart = start,
                    rangeEndExclusive = end,
                )
            val sumCalculator = MonthSumCalculator(defaultCurrencyCode = getDefaultCurrencyCode())

            val months =
                generateSequence(start) { it.plus(DatePeriod(months = 1)) }
                    .takeWhile { it < end }
                    .toList()
                    .mapNotNull { month ->
                        val payments = mutableListOf<UpcomingPaymentData>()
                        recurringExpenses.forEach { expense ->
                            UpcomingPaymentsExpander.expandPastMonth(
                                expense = expense,
                                schedule = schedule,
                                yearMonthIterator = month,
                                from = from,
                                paidDates = paidDatesByExpenseId[expense.id].orEmpty(),
                                unpaidPayments = payments,
                                paidPayments = payments,
                            )
                        }
                        payments.sortBy { it.nextPaymentRemainingDays }
                        val (paidPayments, openPayments) = payments.partition { it.countsAsPaid }
                        val isOnlyForOverdue = month < pastStart
                        when {
                            isOnlyForOverdue && openPayments.isEmpty() -> {
                                null
                            }

                            payments.isEmpty() && month != currentMonth -> {
                                null
                            }

                            else -> {
                                UpcomingMonth(
                                    firstDay = month,
                                    title = month.toMonthYearStringUTC(),
                                    isPast = month < currentMonth,
                                    openPayments = openPayments,
                                    paidPayments = if (isOnlyForOverdue) emptyList() else paidPayments,
                                    paid = sumCalculator.computeSum(paidPayments),
                                    overdue = sumCalculator.computeSum(openPayments.filter { it.isOverdue }),
                                    upcoming = sumCalculator.computeSum(openPayments.filter { !it.isOverdue }),
                                    toPay = sumCalculator.computeSum(openPayments),
                                )
                            }
                        }
                    }
            // The current month is always in the list, but alone and without payments it says nothing.
            if (months.all { it.openPayments.isEmpty() && it.paidPayments.isEmpty() }) emptyList() else months
        }

    private fun RecurringExpenseData.getFirstOpenDayBefore(
        end: LocalDate,
        paidDates: Set<Long>,
    ): LocalDate? {
        val firstDay = firstPayment?.toLocalDateTime(TimeZone.UTC)?.date ?: return null
        return getPaymentDaysBetween(firstDay, end)
            .firstOrNull { it.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() !in paidDates }
    }

    private fun LocalDate.firstDayOfMonth() = LocalDate(year, month, 1)

    /**
     * Computes the month sums of one list build. Reads the currency settings only once and
     * exchanges every distinct price only once, instead of once per payment.
     *
     * @param defaultCurrencyCode the currency to exchange into
     */
    private inner class MonthSumCalculator(
        private val defaultCurrencyCode: String,
    ) {
        /** Holds `null` for prices without an exchange rate. */
        private val exchangedPrices = mutableMapOf<CurrencyValue, Float?>()

        suspend fun computeSum(payments: List<UpcomingPaymentData>): PaymentsSum {
            var sum = 0.0
            var convertedCount = 0
            var atLeastOneWasExchanged = false
            payments.forEach { payment ->
                // Not getOrPut, because it would look up a missing exchange rate again for every payment.
                if (payment.price !in exchangedPrices) {
                    exchangedPrices[payment.price] =
                        exchangeRateProvider.exchangeCurrencyValue(payment.price, defaultCurrencyCode)?.value
                }
                exchangedPrices[payment.price]?.let { exchangedPrice ->
                    sum += exchangedPrice
                    convertedCount++
                    if (payment.price.currencyCode != defaultCurrencyCode) {
                        atLeastOneWasExchanged = true
                    }
                }
            }
            val isIncomplete = convertedCount < payments.size
            if (isIncomplete && convertedCount == 0) {
                return PaymentsSum(0.0, Constants.UNAVAILABLE_SUM, isIncomplete = true)
            }
            val currencyPrefix = if (atLeastOneWasExchanged) "~" else ""
            return PaymentsSum(sum, currencyPrefix + sum.toCurrencyString(defaultCurrencyCode), isIncomplete)
        }
    }

    private suspend fun getDefaultCurrencyCode(): String {
        return defaultCurrency.first().ifBlank { getSystemCurrencyCode() }
    }

    companion object {
        const val PAST_MONTHS_COUNT = 3
    }
}
