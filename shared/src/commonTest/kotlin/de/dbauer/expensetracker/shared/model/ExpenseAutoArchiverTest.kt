package de.dbauer.expensetracker.shared.model

import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.database.AutoArchiveCandidate
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.viewmodel.RecurringExpenseViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseAutoArchiverTest {
    private val today = LocalDate(2026, 3, 10)
    private val start = LocalDateTime(2026, 3, 10, 22, 0).toInstant(TimeZone.currentSystemDefault())
    private val repository = FakeExpenseRepository()
    private val reported = mutableListOf<List<String?>>()

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `ended expenses are archived on start and leave the total`() =
        runTest {
            repository.insert(expense(1, "Subscription", 77f, today.minus(2, DateTimeUnit.DAY)))
            repository.insert(expense(2, "Rent", 100f, endDate = null))
            val userPreferences = FakeUserPreferencesRepository().apply { defaultCurrency.save("USD") }
            val viewModel = RecurringExpenseViewModel(repository, FakeExchangeRateProvider(), userPreferences)
            try {
                runCurrent()
                assertEquals(177f, viewModel.filteredMonthlyExpense)

                startArchiver()
                assertEquals(listOf("Rent"), viewModel.filteredExpenses.map { it.expense.name })
                assertEquals(100f, viewModel.filteredMonthlyExpense)
                assertEquals(listOf(1), repository.allArchivedRecurringExpenses.first().map { it.id })
                assertEquals(listOf(listOf<String?>("Subscription")), reported)
            } finally {
                // Otherwise the test waits for its endless check for a new day.
                viewModel.viewModelScope.cancel()
            }
        }

    @Test
    fun `an expense saved with a past end date is archived`() =
        runTest {
            val gym = expense(1, "Gym", 10f, endDate = null)
            repository.insert(gym)
            startArchiver()
            assertEquals(emptyList(), reported)

            repository.update(gym.copy(endDate = today.minus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)))
            runCurrent()
            assertEquals(listOf(listOf<String?>("Gym")), reported)
        }

    @Test
    fun `an expense is archived once when the day after its end date starts`() =
        runTest {
            repository.insert(expense(1, "Gym", 10f, today))
            startArchiver()
            advanceTimeBy(2.hours - 1.minutes)
            assertEquals(emptyList(), reported)

            advanceTimeBy(2.minutes)
            assertEquals(listOf(listOf<String?>("Gym")), reported)

            advanceTimeBy(48.hours)
            assertEquals(1, reported.size)
        }

    @Test
    fun `archived expenses are reported when the app is left meanwhile`() =
        runTest {
            repository.insert(expense(1, "Gym", 10f, today.minus(1, DateTimeUnit.DAY)))
            val slowRepository =
                object : IExpenseRepository by repository {
                    override suspend fun autoArchiveExpired(
                        now: Instant,
                        timeZone: TimeZone,
                    ): List<AutoArchiveCandidate> =
                        repository.autoArchiveExpired(now, timeZone).also { delay(1.seconds) }
                }
            val job = startArchiver(slowRepository)
            job.cancel()
            advanceTimeBy(2.seconds)
            assertEquals(listOf(listOf<String?>("Gym")), reported)
            assertTrue(job.isCompleted)
        }

    private fun TestScope.startArchiver(expenseRepository: IExpenseRepository = repository): Job {
        val archiver = ExpenseAutoArchiver(expenseRepository, now = { start + currentTime.milliseconds })
        val job = backgroundScope.launch { archiver.run { archived -> reported += archived.map { it.name } } }
        runCurrent()
        return job
    }

    private fun expense(
        id: Int,
        name: String,
        price: Float,
        endDate: LocalDate?,
    ) = RecurringExpenseData(
        id = id,
        name = name,
        description = "",
        price = CurrencyValue(price, "USD"),
        monthlyPrice = CurrencyValue(price, "USD"),
        everyXRecurrence = 1,
        recurrence = Recurrence.Monthly,
        tags = emptyList(),
        firstPayment = null,
        notifyForExpense = false,
        endDate = endDate?.atStartOfDayIn(TimeZone.UTC),
    )
}
