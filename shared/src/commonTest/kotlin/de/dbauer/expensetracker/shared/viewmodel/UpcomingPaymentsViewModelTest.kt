package de.dbauer.expensetracker.shared.viewmodel

import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.FakeExchangeRateProvider
import de.dbauer.expensetracker.shared.model.TestExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.AutoArchiveCandidate
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.database.RecurrenceDatabase
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseEntry
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseWithTagsEntry
import de.dbauer.expensetracker.shared.model.database.toRecurringExpenseData
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.toCurrencyString
import de.dbauer.expensetracker.shared.toSystemInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingPaymentsViewModelTest {
    private val defaultCurrencyCode = "EUR"
    private val expenseRepository =
        object : IExpenseRepository {
            var expenses: Flow<List<RecurringExpenseData>> = emptyFlow()
            var tags: Flow<List<Tag>> = emptyFlow()
            override val paymentRecords = MutableStateFlow<Map<Int, Set<Long>>>(emptyMap())

            override val allRecurringExpenses: Flow<List<RecurringExpenseData>>
                get() = expenses
            override val allRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
                get() = expenses
            override val allArchivedRecurringExpenses: Flow<List<RecurringExpenseData>>
                get() = emptyFlow()
            override val allArchivedRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
                get() = emptyFlow()
            override val allTags: Flow<List<Tag>>
                get() = tags

            override fun observeRecurringExpense(id: Int): Flow<RecurringExpenseData?> =
                expenses.map { expenses -> expenses.find { it.id == id } }

            override suspend fun getRecurringExpenseById(id: Int): RecurringExpenseData? {
                return expenses.first().find { it.id == id }
            }

            override suspend fun insert(
                recurringExpense: RecurringExpenseData,
                paidPaymentDates: List<Long>,
            ): Int = recurringExpense.id

            override suspend fun update(
                recurringExpense: RecurringExpenseData,
                paidPaymentDates: List<Long>,
                updatePrices: ((PriceHistory) -> PriceHistory)?,
            ) {}

            override suspend fun updatePriceHistory(
                expenseId: Int,
                transform: (PriceHistory) -> PriceHistory,
            ) = Unit

            override suspend fun updateNotificationState(
                expenseId: Int,
                reminders: List<Reminder>,
            ) {}

            override suspend fun delete(recurringExpense: RecurringExpenseData) {}

            override suspend fun archive(
                expenseId: Int,
                archivedDateEpoch: Long,
            ) {}

            override suspend fun unarchive(expenseId: Int) {}

            override suspend fun clearEndDateIfOverdue(
                expenseId: Int,
                now: Instant,
                timeZone: TimeZone,
            ) {}

            override suspend fun autoArchiveExpired(
                now: Instant,
                timeZone: TimeZone,
            ): List<AutoArchiveCandidate> = emptyList()

            override suspend fun insert(tag: Tag) {}

            override suspend fun update(tag: Tag) {}

            override suspend fun delete(tag: Tag) {}

            override suspend fun markAsPaid(
                expenseId: Int,
                paymentDateEpoch: Long,
            ) {
                paymentRecords.update { it + (expenseId to it[expenseId].orEmpty() + paymentDateEpoch) }
            }

            override suspend fun markAsUnpaid(
                expenseId: Int,
                paymentDateEpoch: Long,
            ) {
                paymentRecords.update { it + (expenseId to it[expenseId].orEmpty() - paymentDateEpoch) }
            }

            override suspend fun getPaymentRecordsForExpense(expenseId: Int): List<Long> {
                return paymentRecords.value[expenseId].orEmpty().toList()
            }
        }

    private lateinit var viewModel: UpcomingPaymentsViewModel

    @BeforeTest
    fun setup() {
        expenseRepository.paymentRecords.value = emptyMap()
        viewModel =
            UpcomingPaymentsViewModel(
                expenseRepository,
                FakeExchangeRateProvider(),
                FakeUserPreferencesRepository(),
            )
    }

    @Test
    fun `payments and month sums use the price of the payment date`() =
        runTest {
            val today = LocalDate(2025, 3, 10)
            val price = CurrencyValue(10f, defaultCurrencyCode)
            val expense =
                RecurringExpenseData(
                    id = 1,
                    name = "Gym",
                    description = "",
                    price = price,
                    monthlyPrice = price,
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = LocalDate(2025, 1, 1).atStartOfDayIn(TimeZone.UTC),
                    notifyForExpense = false,
                ).withPriceHistory(
                    PriceHistory(
                        10f,
                        listOf(PriceChange(LocalDate(2025, 3, 1), 12f), PriceChange(LocalDate(2025, 5, 1), 15f)),
                    ),
                    today,
                )

            val preferences = FakeUserPreferencesRepository().apply { defaultCurrency.save(defaultCurrencyCode) }
            val months =
                UpcomingPaymentsViewModel(expenseRepository, FakeExchangeRateProvider(), preferences)
                    .createUpcomingPaymentData(listOf(expense), today, LocalDate(2025, 6, 1), pastMonths = 2)

            assertEquals(listOf(10f, 10f, 12f, 12f, 15f), months.payments().map { it.price.value })
            // Without a confirmation the first two months and March 1 are paid.
            assertEquals(
                listOf(10f, 10f, 12f).map { it.toCurrencyString(defaultCurrencyCode) },
                months.take(3).map { it.paid.text },
            )
            assertEquals(
                listOf(12f, 15f).map { it.toCurrencyString(defaultCurrencyCode) },
                months.takeLast(2).map { it.toPay.text },
            )
        }

    @Test
    fun `empty recurringExpenses returns empty upcoming payments`() =
        runTest {
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2030, 7, 1)
            val result = viewModel.createUpcomingPaymentData(emptyList(), from, until)
            assertTrue(result.isEmpty())
        }

    @Test
    fun `expense with no next payment date returns nothing`() =
        runTest {
            val name = "My Expense"
            val from = LocalDate(2025, 1, 1)
            val until = LocalDate(2027, 7, 1)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 10f,
                        currencyCode = defaultCurrencyCode,
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until)
            assertTrue(result.isEmpty())
        }

    @Test
    fun `expense with next payment before now skips to future payments`() =
        runTest {
            val name = "My Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 5, 22, 0, 0)
            val payments =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 20f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(payments, from, until)
            assertEquals(
                21,
                result
                    .payments()
                    .find { it.name == name }
                    ?.nextPaymentRemainingDays,
            )
        }

    @Test
    fun `expenses with multiple payments in one month are all included`() =
        runTest {
            val name = "My Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 3, 0, 0)
            val payments =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 50f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Daily,
                        everyXRecurrence = 12,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(payments, from, until)
            val paymentItems = result.payments()
            assertEquals(3, paymentItems.size) // 3 payments (1 header excluded)
            assertEquals(2, paymentItems[0].nextPaymentRemainingDays)
            assertEquals(14, paymentItems[1].nextPaymentRemainingDays)
            assertEquals(26, paymentItems[2].nextPaymentRemainingDays)
        }

    @Test
    fun `expenses with foreign currency prefix sum with about symbol`() =
        runTest {
            val name = "My Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 1, 0, 0)
            val payments =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 30f,
                        currencyCode = "AUD",
                        recurrence = RecurrenceDatabase.Weekly,
                        everyXRecurrence = 2,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(payments, from, until)
            val header = result.first()
            assertTrue(header.toPay.text.startsWith("~"))
        }

    @Test
    fun `expenses with no foreign currency do not prefix sum with about symbol`() =
        runTest {
            val name = "My Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 1, 0, 0)
            val payments =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 30f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Weekly,
                        everyXRecurrence = 2,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(payments, from, until)
            val header = result.first()
            assertTrue(!header.toPay.text.startsWith("~"))
        }

    @Test
    fun `upcoming payments sorted by remaining days`() =
        runTest {
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val payments =
                listOf(
                    getTestExpense(
                        name = "My Expense 1",
                        price = 100f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = LocalDateTime(2024, 6, 15, 0, 0).toInstant(TimeZone.UTC),
                    ),
                    getTestExpense(
                        name = "My Expense 2",
                        price = 50f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = LocalDateTime(2022, 6, 5, 0, 0).toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(payments, from, until)
            val paymentDates =
                result
                    .payments()
                    .map { it.nextPaymentRemainingDays }
            assertTrue(paymentDates == paymentDates.sorted())
        }

    @Test
    fun `manual confirmation expense shows unpaid items`() =
        runTest {
            val name = "Manual Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 10, 0, 0)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 25f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                        requireManualConfirmation = true,
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until)
            val paymentItems = result.payments()
            assertEquals(1, paymentItems.size)
            assertEquals(name, paymentItems[0].name)
            assertTrue(paymentItems[0].requiresConfirmation)
            assertTrue(!paymentItems[0].isPaid)
        }

    @Test
    fun `manual confirmation expense shows paid item in current month`() =
        runTest {
            val name = "Manual Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 10, 0, 0)
            val expense =
                getTestExpense(
                    name = name,
                    price = 30f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    requireManualConfirmation = true,
                )

            // Mark the payment as paid
            val paymentDateEpoch =
                LocalDate(2025, 6, 10).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            expenseRepository.markAsPaid(expense.id, paymentDateEpoch)

            val result = viewModel.createUpcomingPaymentData(listOf(expense), from, until)
            val paymentItems = result.payments()

            assertEquals(1, paymentItems.size)
            assertTrue(paymentItems[0].isPaid)
            assertEquals(paymentItems, result.single().paidPayments)
        }

    @Test
    fun `manual confirmation expense shows paid item in future month so it can be undone`() =
        runTest {
            val name = "Manual Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 8, 1)
            val firstPayment = LocalDateTime(2025, 6, 10, 0, 0)
            val expense =
                getTestExpense(
                    name = name,
                    price = 40f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    requireManualConfirmation = true,
                )

            // Mark the NEXT month's payment as paid
            val nextMonthPaymentDateEpoch =
                LocalDate(2025, 7, 10).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            expenseRepository.markAsPaid(expense.id, nextMonthPaymentDateEpoch)

            val result = viewModel.createUpcomingPaymentData(listOf(expense), from, until)
            val allPaymentItems = result.payments()

            // Current month: unpaid item for June
            val juneItems = result.first().openPayments
            assertEquals(1, juneItems.size)
            assertTrue(!juneItems[0].isPaid)

            // Next month: paid item for July should still be visible (not disappear)
            val julyItems = allPaymentItems.filter { it.isPaid }
            assertEquals(1, julyItems.size)
            assertTrue(julyItems[0].isPaid)
            assertTrue(julyItems[0].requiresConfirmation)

            assertEquals(julyItems, result.last().paidPayments)
        }

    @Test
    fun `manual confirmation overdue unpaid expense appears in current month`() =
        runTest {
            val name = "Overdue Expense"
            // from is June 15, but firstPayment was June 5 — so the June 5 occurrence is overdue
            val from = LocalDate(2025, 6, 15)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 5, 0, 0)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 15f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                        requireManualConfirmation = true,
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until)
            val paymentItems = result.payments()
            assertEquals(1, paymentItems.size)
            assertEquals(name, paymentItems[0].name)
            // Remaining days should be negative (overdue)
            assertTrue(paymentItems[0].nextPaymentRemainingDays < 0)
            assertTrue(!paymentItems[0].isPaid)
        }

    @Test
    fun `manual confirmation paid items are excluded from monthly sum`() =
        runTest {
            val name1 = "Paid Expense"
            val name2 = "Unpaid Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 7, 1)
            val firstPayment = LocalDateTime(2025, 6, 10, 0, 0)
            val expense1 =
                getTestExpense(
                    name = name1,
                    price = 100f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            val expense2 =
                getTestExpense(
                    name = name2,
                    price = 50f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    requireManualConfirmation = true,
                )

            // Mark expense1 as paid
            val paymentDateEpoch =
                LocalDate(2025, 6, 10).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            expenseRepository.markAsPaid(expense1.id, paymentDateEpoch)

            val result = viewModel.createUpcomingPaymentData(listOf(expense1, expense2), from, until)
            // The sum should only include the unpaid expense (50), not the paid one (100)
            assertEquals(50.0, result.single().toPay.value)
            assertEquals(100.0, result.single().paid.value)
            val paymentItems = result.payments()
            val paidItems = paymentItems.filter { it.isPaid }
            val unpaidItems = paymentItems.filter { !it.isPaid }
            assertEquals(1, paidItems.size)
            assertEquals(1, unpaidItems.size)
            assertEquals(name1, paidItems[0].name)
            assertEquals(name2, unpaidItems[0].name)
        }

    @Test
    fun `manual confirmation expense not shown as overdue in future months`() =
        runTest {
            val name = "Future Expense"
            val from = LocalDate(2025, 6, 15)
            val until = LocalDate(2025, 8, 1)
            val firstPayment = LocalDateTime(2025, 7, 5, 0, 0)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 20f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                        requireManualConfirmation = true,
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until)
            val paymentItems = result.payments()
            assertEquals(1, paymentItems.size)
            assertEquals(name, paymentItems[0].name)
            // The payment is in the future, so remaining days should be positive
            assertTrue(paymentItems[0].nextPaymentRemainingDays > 0)
        }

    @Test
    fun `marking as paid produces same result on rebuild`() =
        runTest {
            val name = "Manual Expense"
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 8, 1)
            val firstPayment = LocalDateTime(2025, 6, 10, 0, 0)
            val expense =
                getTestExpense(
                    name = name,
                    price = 40f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    requireManualConfirmation = true,
                )

            // Build the list without any paid records
            val resultBefore = viewModel.createUpcomingPaymentData(listOf(expense), from, until)
            val unpaidItems = resultBefore.payments()
            assertEquals(2, unpaidItems.size)
            assertTrue(unpaidItems.all { !it.isPaid })

            // Mark the June payment as paid
            val paymentDateEpoch =
                LocalDate(2025, 6, 10).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            expenseRepository.markAsPaid(expense.id, paymentDateEpoch)

            // Rebuild the list with the paid record
            val resultAfter = viewModel.createUpcomingPaymentData(listOf(expense), from, until)
            val paidItems =
                resultAfter.payments().filter {
                    it.isPaid
                }
            val stillUnpaid =
                resultAfter.payments().filter {
                    !it.isPaid
                }
            assertEquals(1, paidItems.size)
            assertEquals(1, stillUnpaid.size)
            assertEquals(name, paidItems[0].name)

            // Verify the total structure is consistent
            assertEquals(2, resultAfter.size) // June and July
            assertEquals(listOf(1, 0), resultAfter.map { it.paidPayments.size })
        }

    @Test
    fun `past months show auto-advance expense occurrences`() =
        runTest {
            val name = "Netflix"
            // from = April 1, looking back 3 months (Jan, Feb, Mar)
            val from = LocalDate(2025, 4, 1)
            val until = LocalDate(2025, 5, 1)
            val firstPayment = LocalDateTime(2025, 1, 15, 0, 0)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 10f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until, pastMonths = 3)
            val paymentItems = result.payments()

            // Should have 4 items: Jan 15, Feb 15, Mar 15 (past), Apr 15 (upcoming)
            assertEquals(4, paymentItems.size)

            // Past items have negative remaining days
            val pastItems = paymentItems.filter { it.nextPaymentRemainingDays < 0 }
            assertEquals(3, pastItems.size)

            // Upcoming item has positive remaining days
            val upcomingItems = paymentItems.filter { it.nextPaymentRemainingDays >= 0 }
            assertEquals(1, upcomingItems.size)
        }

    @Test
    fun `past months come before the current month and count automatic payments as paid`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Netflix",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 1, 15).atStartOfDayIn(TimeZone.UTC),
                )

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 4, 1),
                    LocalDate(2025, 5, 1),
                    pastMonths = 3,
                )

            assertEquals((1..4).map { LocalDate(2025, it, 1) }, result.map { it.firstDay })
            assertEquals(listOf(true, true, true, false), result.map { it.isPast })
            assertEquals(listOf(1, 1, 1, 0), result.map { it.paidPayments.size })
            assertEquals(listOf(0, 0, 0, 1), result.map { it.openPayments.size })
        }

    @Test
    fun `no past items when pastMonths is 0`() =
        runTest {
            val name = "Netflix"
            val from = LocalDate(2025, 4, 1)
            val until = LocalDate(2025, 5, 1)
            val firstPayment = LocalDateTime(2025, 1, 15, 0, 0)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 10f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until, pastMonths = 0)
            val paymentItems = result.payments()

            // Only the upcoming Apr 15 item
            assertEquals(1, paymentItems.size)
            assertTrue(paymentItems[0].nextPaymentRemainingDays >= 0)
            assertFalse(result.any { it.isPast })
        }

    @Test
    fun `past months show manual confirmation expense with paid and unpaid state`() =
        runTest {
            val name = "Rent"
            val from = LocalDate(2025, 4, 1)
            val until = LocalDate(2025, 5, 1)
            val firstPayment = LocalDateTime(2025, 1, 5, 0, 0)
            val expense =
                getTestExpense(
                    name = name,
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    requireManualConfirmation = true,
                )

            // Mark Jan and Feb as paid, leave Mar unpaid
            val janEpoch = LocalDate(2025, 1, 5).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            val febEpoch = LocalDate(2025, 2, 5).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            expenseRepository.markAsPaid(expense.id, janEpoch)
            expenseRepository.markAsPaid(expense.id, febEpoch)

            val result = viewModel.createUpcomingPaymentData(listOf(expense), from, until, pastMonths = 3)
            val paymentItems = result.payments()

            // 4 items total: Jan (paid), Feb (paid), Mar (unpaid past), Apr (unpaid upcoming)
            assertEquals(4, paymentItems.size)

            val paidItems = paymentItems.filter { it.isPaid }
            val unpaidItems = paymentItems.filter { !it.isPaid }
            assertEquals(2, paidItems.size) // Jan and Feb
            assertEquals(2, unpaidItems.size) // Mar (past, overdue) and Apr (upcoming)

            // Every month once, with the paid payments apart from the open ones
            assertEquals(listOf(1, 1, 0, 0), result.map { it.paidPayments.size })
            assertEquals(listOf(0, 0, 1, 1), result.map { it.openPayments.size })
            assertEquals(listOf(LocalDate(2025, 3, 5).toEpoch()), result.earlierOverdueDates())
        }

    @Test
    fun `expense with first payment after past window produces no past entries`() =
        runTest {
            val name = "New Subscription"
            val from = LocalDate(2025, 4, 1)
            val until = LocalDate(2025, 5, 1)
            // First payment is in April (current month), not in the past window
            val firstPayment = LocalDateTime(2025, 4, 10, 0, 0)
            val expenses =
                listOf(
                    getTestExpense(
                        name = name,
                        price = 20f,
                        currencyCode = defaultCurrencyCode,
                        recurrence = RecurrenceDatabase.Monthly,
                        everyXRecurrence = 1,
                        firstPayment = firstPayment.toInstant(TimeZone.UTC),
                    ),
                )

            val result = viewModel.createUpcomingPaymentData(expenses, from, until, pastMonths = 3)
            val paymentItems = result.payments()

            // Only one item in April (upcoming), no past items
            assertEquals(1, paymentItems.size)
            assertTrue(paymentItems[0].nextPaymentRemainingDays >= 0)
            assertFalse(result.any { it.isPast })
        }

    @Test
    fun `list starts with the current month if there are no past payments`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "New Expense",
                    price = 50f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 4, 20).atStartOfDayIn(TimeZone.UTC),
                )

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 4, 1),
                    LocalDate(2025, 5, 1),
                    pastMonths = 3,
                )

            assertEquals(listOf(LocalDate(2025, 4, 1)), result.map { it.firstDay })
        }

    @Test
    fun `overdue payment of the current month is open but not from an earlier month`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 2, 5).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            expenseRepository.markAsPaid(expense.id, LocalDate(2025, 2, 5).toEpoch())

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 3, 30),
                    LocalDate(2025, 5, 1),
                    pastMonths = 1,
                )

            val (february, march, april) = result
            assertEquals(listOf(true), february.paidPayments.map { it.isPaid })
            assertEquals(listOf(true), march.openPayments.map { it.isOverdue })
            assertEquals(march.toPay, march.overdue)
            assertEquals(listOf(false), april.openPayments.map { it.isOverdue })
            assertEquals(april.toPay, april.upcoming)
            assertTrue(result.earlierOverdueDates().isEmpty())
        }

    @Test
    fun `paid payment of the current month stays in the current month`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 3, 5).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            expenseRepository.markAsPaid(expense.id, LocalDate(2025, 3, 5).toEpoch())

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 3, 30),
                    LocalDate(2025, 5, 1),
                    pastMonths = 1,
                )

            assertEquals(listOf(LocalDate(2025, 3, 1), LocalDate(2025, 4, 1)), result.map { it.firstDay })
            assertEquals(listOf(1, 0), result.map { it.paidPayments.size })
            assertEquals(listOf(0, 1), result.map { it.openPayments.size })
        }

    @Test
    fun `unpaid payment of a past month is overdue in its month until it is paid`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 1, 5).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            val from = LocalDate(2025, 4, 1)
            val until = LocalDate(2025, 5, 1)

            val before = viewModel.createUpcomingPaymentData(listOf(expense), from, until, pastMonths = 3)
            assertEquals(listOf(1, 1, 1, 1), before.map { it.openPayments.size })
            assertEquals((1..3).map { LocalDate(2025, it, 5).toEpoch() }, before.earlierOverdueDates())

            expenseRepository.markAsPaid(expense.id, LocalDate(2025, 1, 5).toEpoch())

            val after = viewModel.createUpcomingPaymentData(listOf(expense), from, until, pastMonths = 3)
            assertEquals(before.map { it.firstDay }, after.map { it.firstDay })
            assertEquals(listOf(0, 1, 1, 1), after.map { it.openPayments.size })
            assertEquals(listOf(1, 0, 0, 0), after.map { it.paidPayments.size })
            assertEquals((2..3).map { LocalDate(2025, it, 5).toEpoch() }, after.earlierOverdueDates())
        }

    @Test
    fun `month with paid and open payments appears only once`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Biweekly Expense",
                    price = 50f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Daily,
                    everyXRecurrence = 14,
                    firstPayment = LocalDate(2025, 3, 5).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            expenseRepository.markAsPaid(expense.id, LocalDate(2025, 3, 5).toEpoch())

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 3, 30),
                    LocalDate(2025, 5, 1),
                    pastMonths = 1,
                )

            assertEquals(listOf(LocalDate(2025, 3, 1), LocalDate(2025, 4, 1)), result.map { it.firstDay })
            val march = result.first()
            assertEquals(listOf(LocalDate(2025, 3, 5).toEpoch()), march.paidPayments.map { it.paymentDateEpoch })
            assertEquals(listOf(LocalDate(2025, 3, 19).toEpoch()), march.openPayments.map { it.paymentDateEpoch })
        }

    @Test
    fun `past months with only unpaid payments are included`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 2, 5).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 4, 1),
                    LocalDate(2025, 5, 1),
                    pastMonths = 3,
                )

            assertEquals(listOf(true, true, false), result.map { it.isPast })
            assertTrue(result.all { it.openPayments.size == 1 && it.paidPayments.isEmpty() })
            assertEquals(listOf(0.0, 0.0, 0.0), result.map { it.paid.value })
        }

    @Test
    fun `expense past endDate is excluded from upcoming list`() =
        runTest {
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2026, 6, 1)
            val firstPayment = LocalDateTime(2025, 1, 10, 0, 0).toInstant(TimeZone.UTC)
            val ended =
                getTestExpense(
                    name = "Ended",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment,
                    endDate = LocalDateTime(2025, 4, 30, 0, 0).toInstant(TimeZone.UTC),
                )
            val ongoing =
                getTestExpense(
                    name = "Ongoing",
                    price = 5f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment,
                    endDate = null,
                )

            val result = viewModel.createUpcomingPaymentData(listOf(ended, ongoing), from, until)
            val names = result.payments().map { it.name }
            assertTrue(names.contains("Ongoing"))
            assertTrue(!names.contains("Ended"))
        }

    @Test
    fun `expense with endDate equal to payment day is still included`() =
        runTest {
            val from = LocalDate(2025, 6, 1)
            val until = LocalDate(2025, 9, 1)
            val firstPayment = LocalDateTime(2025, 6, 15, 0, 0).toInstant(TimeZone.UTC)
            val expense =
                getTestExpense(
                    name = "EndsOnPayment",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = firstPayment,
                    endDate = LocalDateTime(2025, 7, 15, 0, 0).toInstant(TimeZone.UTC),
                )

            val result = viewModel.createUpcomingPaymentData(listOf(expense), from, until)
            val paymentItems = result.payments()
            assertEquals(2, paymentItems.size) // June 15 + July 15 (endDate), no August
        }

    @Test
    fun `horizon clamps upcoming list to configured window`() =
        runTest {
            val from = LocalDate(2025, 1, 1)
            // 3-month horizon: April 1 onward must be excluded
            val until = LocalDate(2025, 4, 1)
            val inHorizon =
                getTestExpense(
                    name = "InHorizon",
                    price = 5f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Monthly,
                    everyXRecurrence = 1,
                    firstPayment = LocalDateTime(2025, 2, 10, 0, 0).toInstant(TimeZone.UTC),
                )
            val outOfHorizon =
                getTestExpense(
                    name = "OutOfHorizon",
                    price = 5f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Yearly,
                    everyXRecurrence = 1,
                    firstPayment = LocalDateTime(2025, 7, 10, 0, 0).toInstant(TimeZone.UTC),
                )

            val result = viewModel.createUpcomingPaymentData(listOf(inHorizon, outOfHorizon), from, until)
            val names = result.payments().map { it.name }
            assertTrue(names.contains("InHorizon"))
            assertTrue(!names.contains("OutOfHorizon"))
        }

    @Test
    fun `payment without exchange rate makes the sum incomplete`() =
        runTest {
            val result = createWithoutRateForSsp("EUR" to 10f, "SSP" to 5f)

            assertTrue(result.toPay.isIncomplete)
            assertEquals(10f.toCurrencyString("EUR"), result.toPay.text)
            assertFalse(result.paid.isIncomplete)
        }

    @Test
    fun `sum is not available if no payment could be converted`() =
        runTest {
            val result = createWithoutRateForSsp("SSP" to 5f)

            assertTrue(result.toPay.isIncomplete)
            assertEquals("–", result.toPay.text)
        }

    @Test
    fun `sum is complete if all payments could be converted`() =
        runTest {
            val result = createWithoutRateForSsp("EUR" to 10f, "USD" to 5f)

            assertFalse(result.toPay.isIncomplete)
            assertEquals("~" + 20f.toCurrencyString("EUR"), result.toPay.text)
        }

    @Test
    fun `payments are sorted by date with the paid ones at the end of the month`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Weekly",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    recurrence = RecurrenceDatabase.Weekly,
                    firstPayment = LocalDate(2025, 6, 2).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            listOf(23, 9).forEach { expenseRepository.markAsPaid(expense.id, LocalDate(2025, 6, it).toEpoch()) }

            val result =
                viewModel.createUpcomingPaymentData(listOf(expense), LocalDate(2025, 6, 10), LocalDate(2025, 7, 1))

            assertEquals(
                listOf(2, 16, 30, 9, 23).map { LocalDate(2025, 6, it).toEpoch() },
                result.payments().map { it.paymentDateEpoch },
            )
            val month = result.single()
            assertEquals(20.0, month.paid.value)
            assertEquals(10.0, month.overdue.value)
            assertEquals(20.0, month.upcoming.value)
            assertEquals(30.0, month.toPay.value)
        }

    @Test
    fun `current month without payments is included if there are other months`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Later",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 8, 1).atStartOfDayIn(TimeZone.UTC),
                )

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense),
                    LocalDate(2025, 6, 10),
                    LocalDate(2025, 9, 1),
                    pastMonths = 3,
                )

            assertEquals(listOf(LocalDate(2025, 6, 1), LocalDate(2025, 8, 1)), result.map { it.firstDay })
            assertEquals(0.0, result.first().toPay.value)
            assertFalse(result.first().toPay.isIncomplete)
        }

    @Test
    fun `automatic payment is upcoming until its day is over`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Automatic",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 6, 10).atStartOfDayIn(TimeZone.UTC),
                )
            val until = LocalDate(2025, 7, 1)

            val today =
                viewModel.createUpcomingPaymentData(listOf(expense), LocalDate(2025, 6, 10), until).single()
            val tomorrow =
                viewModel.createUpcomingPaymentData(listOf(expense), LocalDate(2025, 6, 11), until).single()

            assertEquals(10.0, today.upcoming.value)
            assertEquals(0.0, today.paid.value)
            assertEquals(0.0, tomorrow.toPay.value)
            assertEquals(10.0, tomorrow.paid.value)
        }

    @Test
    fun `manual payment is upcoming on its day and overdue afterwards`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 6, 10).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            val until = LocalDate(2025, 7, 1)

            val today =
                viewModel.createUpcomingPaymentData(listOf(expense), LocalDate(2025, 6, 10), until).single()
            val tomorrow =
                viewModel.createUpcomingPaymentData(listOf(expense), LocalDate(2025, 6, 11), until).single()

            assertEquals(listOf(1000.0, 0.0), listOf(today.upcoming.value, today.overdue.value))
            assertEquals(listOf(0.0, 1000.0), listOf(tomorrow.upcoming.value, tomorrow.overdue.value))
        }

    @Test
    fun `older months are only included with their overdue payments`() =
        runTest {
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2024, 1, 5).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            val automatic =
                getTestExpense(
                    name = "Automatic",
                    price = 10f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2024, 1, 20).atStartOfDayIn(TimeZone.UTC),
                )
            // Everything is paid until March 2025, except May 2024.
            generateSequence(LocalDate(2024, 1, 5)) { it.plus(DatePeriod(months = 1)) }
                .takeWhile { it <= LocalDate(2025, 3, 5) }
                .filter { it != LocalDate(2024, 5, 5) }
                .forEach { expenseRepository.markAsPaid(expense.id, it.toEpoch()) }

            val result =
                viewModel.createUpcomingPaymentData(
                    listOf(expense, automatic),
                    LocalDate(2025, 4, 1),
                    LocalDate(2025, 5, 1),
                    pastMonths = 3,
                )

            assertEquals(
                listOf(LocalDate(2024, 5, 1)) + (1..4).map { LocalDate(2025, it, 1) },
                result.map { it.firstDay },
            )
            val oldMonth = result.first()
            assertEquals(listOf("Rent"), oldMonth.openPayments.map { it.name })
            assertTrue(oldMonth.paidPayments.isEmpty())
            // Not listed, but still part of what was paid in this month.
            assertEquals(10.0, oldMonth.paid.value)
            assertEquals(listOf(LocalDate(2024, 5, 5).toEpoch()), result.earlierOverdueDates())
        }

    @Test
    fun `negative prices reduce the sums`() =
        runTest {
            val firstPayment = LocalDate(2025, 6, 15).atStartOfDayIn(TimeZone.UTC)
            val expenses =
                listOf("Rent" to 100f, "Refund" to -30f).map { (name, price) ->
                    getTestExpense(name, price, defaultCurrencyCode, firstPayment = firstPayment)
                }

            val month =
                viewModel
                    .createUpcomingPaymentData(expenses, LocalDate(2025, 6, 1), LocalDate(2025, 7, 1))
                    .single()

            assertEquals(70.0, month.toPay.value)
        }

    @Test
    fun `payments change with the day and the paid marks and the currency`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            var now = LocalDateTime(2025, 6, 10, 12, 0).toSystemInstant()
            val preferences = FakeUserPreferencesRepository().apply { defaultCurrency.save("EUR") }
            val expense =
                getTestExpense(
                    name = "Rent",
                    price = 1000f,
                    currencyCode = defaultCurrencyCode,
                    firstPayment = LocalDate(2025, 6, 10).atStartOfDayIn(TimeZone.UTC),
                    requireManualConfirmation = true,
                )
            expenseRepository.expenses = MutableStateFlow(listOf(expense))
            val viewModel =
                UpcomingPaymentsViewModel(
                    expenseRepository,
                    FakeExchangeRateProvider(),
                    preferences,
                    now = { now },
                )
            try {
                val states = viewModel.upcomingPayments.filterNotNull().map { it.months.first() }
                assertEquals(1000.0, states.first { it.upcoming.value > 0 }.toPay.value)

                now += 1.days
                assertEquals(1000.0, states.first { it.overdue.value > 0 }.toPay.value)

                expenseRepository.markAsPaid(expense.id, LocalDate(2025, 6, 10).toEpoch())
                assertEquals(0.0, states.first { it.paid.value > 0 }.toPay.value)

                preferences.defaultCurrency.save("USD")
                states.first { it.paid.text.startsWith("~") }
            } finally {
                viewModel.viewModelScope.cancel()
                Dispatchers.resetMain()
            }
        }

    private suspend fun createWithoutRateForSsp(vararg prices: Pair<String, Float>): UpcomingMonth {
        val expenses =
            prices.map { (currencyCode, price) ->
                getTestExpense(
                    name = currencyCode,
                    price = price,
                    currencyCode = currencyCode,
                    firstPayment = LocalDateTime(2025, 6, 15, 0, 0).toInstant(TimeZone.UTC),
                )
            }
        return UpcomingPaymentsViewModel(
            expenseRepository,
            TestExchangeRateProvider("SSP"),
            FakeUserPreferencesRepository(),
        ).createUpcomingPaymentData(expenses, LocalDate(2025, 6, 1), LocalDate(2025, 7, 1)).single()
    }

    /** All payments in the order they are shown. */
    private fun List<UpcomingMonth>.payments() = flatMap { it.openPayments + it.paidPayments }

    private fun List<UpcomingMonth>.earlierOverdueDates() =
        UpcomingPayments(this).earlierOverduePayments.map { it.paymentDateEpoch }

    private fun LocalDate.toEpoch() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

    private fun getTestExpense(
        name: String,
        price: Float,
        currencyCode: String,
        everyXRecurrence: Int = 1,
        recurrence: RecurrenceDatabase = RecurrenceDatabase.Monthly,
        firstPayment: Instant? = null,
        requireManualConfirmation: Boolean = false,
        endDate: Instant? = null,
    ): RecurringExpenseData {
        return RecurringExpenseWithTagsEntry(
            expense =
                RecurringExpenseEntry(
                    id = name.hashCode() + price.hashCode(),
                    name = name,
                    description = "",
                    price = price,
                    everyXRecurrence = everyXRecurrence,
                    recurrence = recurrence.value,
                    firstPayment = firstPayment?.toEpochMilliseconds(),
                    currencyCode = currencyCode,
                    notifyForExpense = false,
                    requireManualConfirmation = requireManualConfirmation,
                    endDate = endDate?.toEpochMilliseconds(),
                ),
            tags = emptyList(),
            reminders = emptyList(),
        ).toRecurringExpenseData(defaultCurrencyCode, LocalDate(2025, 6, 1))
    }
}
