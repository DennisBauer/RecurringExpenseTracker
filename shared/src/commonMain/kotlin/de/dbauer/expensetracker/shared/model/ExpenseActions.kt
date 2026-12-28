package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import kotlin.time.Clock
import kotlin.time.Instant

/** What can be done with a saved expense without editing it. */
class ExpenseActions(
    private val expenseRepository: IExpenseRepository,
    private val now: () -> Instant = { Clock.System.now() },
) {
    /** @return undoes the change */
    suspend fun archive(expense: RecurringExpenseData): suspend () -> Unit {
        expenseRepository.archive(expense.id, now().toEpochMilliseconds())
        return { expenseRepository.unarchive(expense.id) }
    }

    /**
     * Also removes an end date that is over. Otherwise the expense would be archived again.
     *
     * @return undoes the change
     */
    suspend fun unarchive(expense: RecurringExpenseData): suspend () -> Unit {
        val unarchivedAt = now()
        expenseRepository.clearEndDateIfOverdue(expense.id, unarchivedAt)
        expenseRepository.unarchive(expense.id)
        return {
            expenseRepository.archive(expense.id, (expense.archivedDate ?: unarchivedAt).toEpochMilliseconds())
        }
    }

    suspend fun delete(expense: RecurringExpenseData) = expenseRepository.delete(expense)
}
