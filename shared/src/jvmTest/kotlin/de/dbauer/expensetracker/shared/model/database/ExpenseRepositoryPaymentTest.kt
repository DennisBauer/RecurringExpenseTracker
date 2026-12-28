package de.dbauer.expensetracker.shared.model.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExpenseRepositoryPaymentTest {
    private val dbFile = File.createTempFile("payment-test", ".db").apply { delete() }
    private val database =
        RecurringExpenseDatabase.getRecurringExpenseDatabase(
            Room
                .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                .setDriver(BundledSQLiteDriver()),
        )
    private val dao = database.recurringExpenseDao()
    private val repository = ExpenseRepository(dao, FakeUserPreferencesRepository())

    @AfterTest
    fun tearDown() {
        database.close()
        listOf("", "-wal", "-shm", ".lck").forEach { File(dbFile.absolutePath + it).delete() }
    }

    @Test
    fun `inserting saves the paid payments of the new expense`() =
        runTest {
            repository.insert(expense, listOf(1L, 2L, 2L))

            val id = savedExpense().id
            assertEquals(mapOf(id to setOf(1L, 2L)), repository.paymentRecords.first())
            assertEquals(2, repository.getPaymentRecordsForExpense(id).size)
        }

    @Test
    fun `updating keeps existing marks and replaces removed ones`() =
        runTest {
            repository.insert(expense, listOf(1L, 2L))
            val saved = savedExpense()
            repository.markAsUnpaid(saved.id, 2L)
            assertEquals(1, dao.getDeletions().size)

            repository.update(saved.copy(name = "Changed"), listOf(1L, 2L, 3L))

            assertEquals("Changed", savedExpense().name)
            assertEquals(listOf(1L, 2L, 3L), repository.getPaymentRecordsForExpense(saved.id).sorted())
            assertTrue(dao.getDeletions().isEmpty())
        }

    @Test
    fun `updating keeps the archive date that changed while editing`() =
        runTest {
            repository.insert(expense)
            val loadedBefore = savedExpense()
            repository.archive(loadedBefore.id, 5L)

            repository.update(loadedBefore.copy(name = "Changed"))
            val archived = repository.getRecurringExpenseById(loadedBefore.id)!!
            assertEquals("Changed", archived.name)
            assertEquals(5L, archived.archivedDate?.toEpochMilliseconds())

            repository.unarchive(loadedBefore.id)
            repository.update(archived)
            assertNull(savedExpense().archivedDate)
        }

    @Test
    fun `the observed expense is null after deleting it`() =
        runTest {
            repository.insert(expense)
            val saved = savedExpense()
            assertEquals(saved, repository.observeRecurringExpense(saved.id).first())

            repository.archive(saved.id, 5L)
            assertEquals(
                5L,
                repository
                    .observeRecurringExpense(saved.id)
                    .first()
                    ?.archivedDate
                    ?.toEpochMilliseconds(),
            )

            repository.delete(saved)
            assertNull(repository.observeRecurringExpense(saved.id).first())
        }

    private suspend fun savedExpense() = repository.allRecurringExpenses.first().single()

    private val expense =
        RecurringExpenseData(
            id = 0,
            name = "Test",
            description = "",
            price = CurrencyValue(10f, "EUR"),
            monthlyPrice = CurrencyValue(10f, "EUR"),
            everyXRecurrence = 1,
            recurrence = Recurrence.Monthly,
            tags = emptyList(),
            firstPayment = null,
            notifyForExpense = false,
            requireManualConfirmation = true,
        )
}
