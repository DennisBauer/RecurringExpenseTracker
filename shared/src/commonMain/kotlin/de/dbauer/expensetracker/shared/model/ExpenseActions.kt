package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import kotlinx.datetime.LocalDate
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

    /**
     * Adds a price or changes an existing one. A new price replaces one that already starts on [startDate],
     * but an existing one is not moved there.
     *
     * @param startDate null for the first price
     * @param previousStartDate when the changed price started before, or null if it is new or the first one
     */
    suspend fun setPrice(
        expenseId: Int,
        price: Float,
        startDate: LocalDate?,
        previousStartDate: LocalDate? = null,
    ) = expenseRepository.updatePriceHistory(expenseId) { history ->
        val others = if (previousStartDate == null) history else history.withoutChange(previousStartDate)
        val isDateTaken = previousStartDate != null && others.changes.any { it.startDate == startDate }
        if (isDateTaken) history else others.withPrice(startDate, price)
    }

    /** @return undoes the change, unless there is a new price from the same day on by then */
    suspend fun deletePriceChange(
        expenseId: Int,
        startDate: LocalDate,
    ): suspend () -> Unit {
        // Not what the user saw, because a sync may have changed or removed it.
        var deleted: PriceChange? = null
        expenseRepository.updatePriceHistory(expenseId) { history ->
            deleted = history.changes.firstOrNull { it.startDate == startDate }
            history.withoutChange(startDate)
        }
        return {
            deleted?.let { change ->
                expenseRepository.updatePriceHistory(expenseId) { history ->
                    val isReplaced = history.changes.any { it.startDate == startDate }
                    if (isReplaced) history else history.withChange(change)
                }
            }
        }
    }

    suspend fun delete(expense: RecurringExpenseData) = expenseRepository.delete(expense)
}
