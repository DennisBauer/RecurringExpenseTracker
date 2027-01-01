package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.systemTimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

data class ExpensePayment(
    val date: LocalDate,
    val isPaid: Boolean,
    val price: CurrencyValue,
) {
    /** Identifies the payment in the paid marks. */
    val dateEpoch: Long
        get() = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
}

data class PaymentsTotal(
    val count: Int,
    val sum: CurrencyTotal,
)

/**
 * @property payments all payments except [nextPayment], newest first. Payments marked as paid are
 * included even if they are in the future or don't fit the schedule anymore.
 * @property nextPaymentProgress how much of the time between the previous scheduled payment and
 * [nextPayment] is over, from 0 to 1
 * @property paid what was paid so far
 * @property openCount payments that wait for the manual confirmation, without [nextPayment]
 * @property remaining what is left until the end date, or null without an end date or if it was not requested
 */
data class ExpensePayments(
    val firstPayment: LocalDate,
    val payments: List<ExpensePayment>,
    val nextPayment: ExpensePayment?,
    val nextPaymentProgress: Float,
    val paid: PaymentsTotal,
    val openCount: Int,
    val remaining: PaymentsTotal?,
)

object ExpensePaymentCalculator {
    /**
     * Without manual confirmation a payment counts as paid from the day it is due.
     *
     * @param paidDates the paid marks of the expense, only used if it requires manual confirmation
     * @param includeRemaining false skips [ExpensePayments.remaining], which goes through every payment until the
     * end date
     * @return null if the expense has no first payment date
     */
    fun calculate(
        expense: RecurringExpenseData,
        paidDates: Set<Long>,
        today: LocalDate,
        timeZone: TimeZone = systemTimeZone(),
        includeRemaining: Boolean = true,
    ): ExpensePayments? {
        val firstPayment = expense.firstPayment?.toUtcDate() ?: return null
        val isManual = expense.requireManualConfirmation
        val markedDays =
            if (isManual) {
                paidDates.map { Instant.fromEpochMilliseconds(it).toUtcDate() }.toSet()
            } else {
                emptySet()
            }
        val archiveDay = expense.archivedDate?.toLocalDateTime(timeZone)?.date
        val lastDay = if (archiveDay == null) today else minOf(archiveDay, today)

        val nextPayment =
            if (archiveDay == null) {
                val from = if (isManual) today else today.nextDay()
                generateSequence(expense.getNextPaymentDayAfter(from)) { day ->
                    expense.getNextPaymentDayAfter(day.nextDay())
                }.firstOrNull { it !in markedDays }
            } else {
                null
            }
        val dueDays = expense.getPaymentDaysBetween(firstPayment, lastDay.nextDay())
        val payments =
            (dueDays + markedDays)
                .distinct()
                .filter { it != nextPayment }
                .sortedDescending()
                .map {
                    ExpensePayment(
                        date = it,
                        isPaid = !isManual || it in markedDays,
                        price = expense.priceOn(it),
                    )
                }

        return ExpensePayments(
            firstPayment = firstPayment,
            payments = payments,
            nextPayment =
                nextPayment?.let {
                    ExpensePayment(date = it, isPaid = false, price = expense.priceOn(it))
                },
            nextPaymentProgress =
                nextPayment?.let {
                    expense.progressUntil(nextPayment = it, firstPayment = firstPayment, today = today)
                }
                    ?: 0f,
            paid = expense.totalOf(payments.filter { it.isPaid }.map { it.date }),
            openCount = payments.count { !it.isPaid },
            remaining =
                expense.endDate?.toUtcDate()?.takeIf { includeRemaining && archiveDay == null }?.let { endDay ->
                    expense.totalOf(
                        if (nextPayment == null) {
                            emptyList()
                        } else {
                            expense
                                .getPaymentDaysBetween(nextPayment, endDay.nextDay())
                                .filter { it !in markedDays }
                        },
                    )
                },
        )
    }

    private fun RecurringExpenseData.progressUntil(
        nextPayment: LocalDate,
        firstPayment: LocalDate,
        today: LocalDate,
    ): Float {
        val previousPayment = getPaymentDaysBetween(firstPayment, nextPayment).lastOrNull() ?: return 0f
        val passedDays = previousPayment.daysUntil(today)
        return (passedDays.toFloat() / previousPayment.daysUntil(nextPayment)).coerceIn(0f, 1f)
    }

    private fun RecurringExpenseData.totalOf(days: List<LocalDate>): PaymentsTotal =
        PaymentsTotal(
            count = days.size,
            sum = CurrencyTotal(days.sumOf { priceHistory.priceAt(it).toDouble() }, price.currencyCode),
        )

    private fun Instant.toUtcDate(): LocalDate = toLocalDateTime(TimeZone.UTC).date

    private fun LocalDate.nextDay(): LocalDate = plus(1, DateTimeUnit.DAY)
}
