package de.dbauer.expensetracker.shared.model

import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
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
    fun `prices are added and changed`() =
        runTest {
            repository.insert(expense)
            val february = LocalDate(2026, 2, 1)
            val april = LocalDate(2026, 4, 1)
            actions.setPrice(1, 12f, startDate = february)
            actions.setPrice(1, 15f, startDate = april)
            assertEquals(
                PriceHistory(10f, listOf(PriceChange(february, 12f), PriceChange(april, 15f))),
                saved()?.priceHistory,
            )

            actions.setPrice(1, 9f, startDate = null)
            actions.setPrice(1, 11f, startDate = today, previousStartDate = february)
            assertEquals(
                PriceHistory(9f, listOf(PriceChange(today, 11f), PriceChange(april, 15f))),
                saved()?.priceHistory,
            )
        }

    @Test
    fun `a price is not moved to the date of another one`() =
        runTest {
            val february = PriceChange(LocalDate(2026, 2, 1), 12f)
            val april = PriceChange(LocalDate(2026, 4, 1), 15f)
            repository.insert(expense)
            listOf(february, april).forEach { actions.setPrice(1, it.price, it.startDate) }

            actions.setPrice(1, 13f, april.startDate, previousStartDate = february.startDate)
            assertEquals(PriceHistory(10f, listOf(february, april)), saved()?.priceHistory)

            actions.setPrice(1, 13f, february.startDate, previousStartDate = february.startDate)
            actions.setPrice(1, 16f, april.startDate)
            assertEquals(
                PriceHistory(10f, listOf(february.copy(price = 13f), april.copy(price = 16f))),
                saved()?.priceHistory,
            )
        }

    @Test
    fun `deleting a price can be undone`() =
        runTest {
            repository.insert(expense)
            val change = PriceChange(LocalDate(2026, 2, 1), 12f)
            actions.setPrice(1, change.price, change.startDate)
            val undo = actions.deletePriceChange(1, change.startDate)
            assertEquals(PriceHistory(10f), saved()?.priceHistory)

            undo()
            assertEquals(PriceHistory(10f, listOf(change)), saved()?.priceHistory)
        }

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

    @Test
    fun `undoing a deleted price keeps a newer one of the same day`() =
        runTest {
            repository.insert(expense)
            val change = PriceChange(LocalDate(2026, 2, 1), 12f)
            actions.setPrice(1, change.price, change.startDate)
            val undo = actions.deletePriceChange(1, change.startDate)
            actions.setPrice(1, 15f, change.startDate)

            undo()
            assertEquals(PriceHistory(10f, listOf(change.copy(price = 15f))), saved()?.priceHistory)
        }

    @Test
    fun `undo restores what was deleted and not what the user saw`() =
        runTest {
            repository.insert(expense)
            val day = LocalDate(2026, 2, 1)
            actions.deletePriceChange(1, day)()
            assertEquals(PriceHistory(10f), saved()?.priceHistory)

            actions.setPrice(1, 15f, day)
            actions.deletePriceChange(1, day)()
            assertEquals(PriceHistory(10f, listOf(PriceChange(day, 15f))), saved()?.priceHistory)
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
