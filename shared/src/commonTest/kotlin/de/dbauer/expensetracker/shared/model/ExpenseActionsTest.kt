package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExpenseActionsTest {
    private val today = LocalDate(2026, 3, 10)
    private val now = today.atTime(12, 0).toInstant(TimeZone.currentSystemDefault())
    private val repository = FakeExpenseRepository()
    private val actions = ExpenseActions(repository) { now }

    @Test
    fun `archiving can be undone`() =
        runTest {
            repository.insert(expense)
            val undo = actions.archive(expense)
            assertEquals(now, saved()?.archivedDate)

            undo()
            assertNull(saved()?.archivedDate)
        }

    @Test
    fun `undoing an unarchive restores the previous archive date`() =
        runTest {
            val archivedDate = today.minus(5, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)
            val archived = expense.copy(archivedDate = archivedDate)
            repository.insert(archived)
            val undo = actions.unarchive(archived)
            assertNull(saved()?.archivedDate)

            undo()
            assertEquals(archivedDate, saved()?.archivedDate)
        }

    @Test
    fun `unarchiving only removes an end date that is over`() =
        runTest {
            val yesterday = today.minus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)
            val over = expense.copy(endDate = yesterday, archivedDate = yesterday)
            repository.insert(over)
            actions.unarchive(over)
            assertNull(saved()?.endDate)

            val lastDay = expense.copy(endDate = today.atStartOfDayIn(TimeZone.UTC), archivedDate = yesterday)
            repository.insert(lastDay)
            actions.unarchive(lastDay)
            assertEquals(lastDay.endDate, saved()?.endDate)
            assertNull(saved()?.archivedDate)
        }

    @Test
    fun `deleting removes the expense`() =
        runTest {
            repository.insert(expense)
            actions.delete(expense)
            assertNull(saved())
        }

    private suspend fun saved() = repository.getRecurringExpenseById(1)

    private val expense =
        RecurringExpenseData(
            id = 1,
            name = "Gym",
            description = "",
            price = CurrencyValue(10f, "USD"),
            monthlyPrice = CurrencyValue(10f, "USD"),
            everyXRecurrence = 1,
            recurrence = Recurrence.Monthly,
            tags = emptyList(),
            firstPayment = null,
            notifyForExpense = false,
        )
}
