package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** @param today decides which price applies */
internal fun RecurringExpenseWithTagsEntry.toRecurringExpenseData(
    defaultCurrencyCode: String,
    today: LocalDate,
): RecurringExpenseData {
    val priceHistory = toPriceHistory()
    val currentPrice = priceHistory.priceAt(today)
    return RecurringExpenseData(
        id = this.expense.id,
        name = this.expense.name!!,
        description = this.expense.description!!,
        price = CurrencyValue(currentPrice, this.expense.currencyCode.ifBlank { defaultCurrencyCode }),
        monthlyPrice =
            CurrencyValue(
                this.expense.getMonthlyPrice(currentPrice),
                this.expense.currencyCode.ifBlank {
                    defaultCurrencyCode
                },
            ),
        everyXRecurrence = this.expense.getInterval(),
        recurrence = getRecurrenceFromDatabaseInt(this.expense.recurrence!!) ?: Recurrence.Monthly,
        tags = this.tags.toTags().sortedBy { it.title },
        firstPayment = this.expense.firstPayment?.let { Instant.fromEpochMilliseconds(it) },
        notifyForExpense = this.expense.notifyForExpense,
        reminders = this.reminders.toReminders(),
        requireManualConfirmation = this.expense.requireManualConfirmation,
        endDate = this.expense.endDate?.let { Instant.fromEpochMilliseconds(it) },
        archivedDate = this.expense.archivedDate?.let { Instant.fromEpochMilliseconds(it) },
        priceHistory = priceHistory,
    )
}

/** @return null for unknown values */
internal fun getRecurrenceFromDatabaseInt(recurrenceInt: Int): Recurrence? {
    return when (recurrenceInt) {
        RecurrenceDatabase.Daily.value -> Recurrence.Daily
        RecurrenceDatabase.Weekly.value -> Recurrence.Weekly
        RecurrenceDatabase.Monthly.value -> Recurrence.Monthly
        RecurrenceDatabase.Yearly.value -> Recurrence.Yearly
        else -> null
    }
}
