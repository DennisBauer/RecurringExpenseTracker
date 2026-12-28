package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData

internal fun RecurringExpenseData.toEntryRecurringExpense(
    defaultCurrencyCode: String,
    uuid: String,
    modifiedAt: Long,
): RecurringExpenseEntry {
    return RecurringExpenseEntry(
        id = this.id,
        name = this.name,
        description = this.description,
        price = this.priceHistory.initialPrice,
        everyXRecurrence = this.everyXRecurrence,
        recurrence = getRecurrenceIntFromUIRecurrence(this.recurrence),
        firstPayment = this.firstPayment?.toEpochMilliseconds(),
        currencyCode = if (defaultCurrencyCode != this.price.currencyCode) this.price.currencyCode else "",
        notifyForExpense = this.notifyForExpense,
        requireManualConfirmation = this.requireManualConfirmation,
        endDate = this.endDate?.toEpochMilliseconds(),
        archivedDate = this.archivedDate?.toEpochMilliseconds(),
        uuid = uuid,
        modifiedAt = modifiedAt,
    )
}

private fun getRecurrenceIntFromUIRecurrence(recurrence: Recurrence): Int {
    return when (recurrence) {
        Recurrence.Daily -> RecurrenceDatabase.Daily.value
        Recurrence.Weekly -> RecurrenceDatabase.Weekly.value
        Recurrence.Monthly -> RecurrenceDatabase.Monthly.value
        Recurrence.Yearly -> RecurrenceDatabase.Yearly.value
    }
}
