package de.dbauer.expensetracker.shared.model.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExpenseRepositoryPriceTest {
    private val dbFile = File.createTempFile("price-test", ".db").apply { delete() }
    private val database =
        RecurringExpenseDatabase.getRecurringExpenseDatabase(
            Room
                .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                .setDriver(BundledSQLiteDriver()),
        )
    private val dao = database.recurringExpenseDao()
    private var now = Instant.parse("2026-06-15T12:00:00Z")
    private val repository = ExpenseRepository(dao, FakeUserPreferencesRepository()) { now }
    private val history =
        PriceHistory(
            8f,
            listOf(PriceChange(LocalDate(2026, 6, 1), 10f), PriceChange(LocalDate(2026, 7, 1), 12f)),
        )

    @AfterTest
    fun tearDown() {
        database.close()
        listOf("", "-wal", "-shm", ".lck").forEach { File(dbFile.absolutePath + it).delete() }
    }

    @Test
    fun `the price of today is used and follows the date`() =
        runTest {
            repository.insert(expense("Test", history))

            val june = savedExpense()
            assertEquals(history, june.priceHistory)
            assertEquals(10f, june.price.value)
            assertEquals(5f, june.monthlyPrice.value)

            now = Instant.parse("2026-07-02T12:00:00Z")
            assertEquals(12f, savedExpense().price.value)
            assertEquals(12f, repository.getRecurringExpenseById(june.id)?.price?.value)
            assertEquals(
                12f,
                repository
                    .observeRecurringExpense(june.id)
                    .first()
                    ?.price
                    ?.value,
            )
        }

    @Test
    fun `updating replaces the history`() =
        runTest {
            repository.insert(expense("Test", history))

            repository.update(savedExpense().withPriceHistory(PriceHistory(5f), LocalDate(2026, 6, 15)))

            assertEquals(PriceHistory(5f), savedExpense().priceHistory)
        }

    @Test
    fun `an edit is applied to the latest prices`() =
        runTest {
            repository.insert(expense("Test", PriceHistory(8f)))
            val opened = savedExpense()
            repository.updatePriceHistory(opened.id) { history }

            val august = PriceChange(LocalDate(2026, 8, 1), 14f)
            repository.update(opened.copy(name = "New")) { it.withChange(august) }

            assertEquals("New", savedExpense().name)
            assertEquals(history.withChange(august), savedExpense().priceHistory)
        }

    @Test
    fun `changing the history counts as a change only if it differs`() =
        runTest {
            repository.insert(expense("Test", history))
            val id = savedExpense().id
            dao.setModifiedAt(id, 1)

            repository.updatePriceHistory(id) { it }
            assertEquals(1, dao.getExpenseById(id)!!.expense.modifiedAt)

            repository.updatePriceHistory(id) { it.withoutChange(LocalDate(2026, 6, 1)) }
            assertEquals(history.withoutChange(LocalDate(2026, 6, 1)), savedExpense().priceHistory)
            assertEquals(now.toEpochMilliseconds(), dao.getExpenseById(id)!!.expense.modifiedAt)

            // Deleted in the meantime.
            repository.updatePriceHistory(99) { PriceHistory(1f) }
        }

    @Test
    fun `sorts by the price of today`() =
        runTest {
            repository.insert(expense("Fixed", PriceHistory(9f)))
            repository.insert(expense("Raised", history))

            assertEquals(listOf("Raised", "Fixed"), repository.allRecurringExpensesByPrice.first().map { it.name })
        }

    @Test
    fun `deleting an expense removes its prices`() =
        runTest {
            repository.insert(expense("Test", history))
            val saved = savedExpense()

            repository.delete(saved)
            repository.insert(expense("Other", PriceHistory(1f)))

            assertTrue(savedExpense().priceHistory.changes.isEmpty())
        }

    private suspend fun savedExpense() = repository.allRecurringExpenses.first().single()

    private fun expense(
        name: String,
        history: PriceHistory,
    ) = RecurringExpenseData(
        id = 0,
        name = name,
        description = "",
        price = CurrencyValue(0f, "EUR"),
        monthlyPrice = CurrencyValue(0f, "EUR"),
        everyXRecurrence = 2,
        recurrence = Recurrence.Monthly,
        tags = emptyList(),
        firstPayment = null,
        notifyForExpense = false,
        priceHistory = history,
    )
}
