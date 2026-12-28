package de.dbauer.expensetracker.shared.viewmodel

import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.model.TestExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseDetailsViewModelTest {
    private val repository = FakeExpenseRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val now = LocalDate(2026, 3, 10).atTime(12, 0).toInstant(TimeZone.currentSystemDefault())
    private var viewModel: ExpenseDetailsViewModel? = null

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a price change updates the cost and the paid sum`() =
        runDetailsTest {
            repository.insert(expense())
            open()
            repository.update(
                expense().withPriceHistory(
                    PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 3, 1), 20f))),
                    LocalDate(2026, 3, 10),
                ),
            )

            val details = assertNotNull(viewModel?.details)
            assertEquals(20f, details.price.original.value)
            assertEquals(240f, details.yearlyPrice.original.value)
            assertEquals(40.0, details.paidSum?.original?.value)
        }

    @Test
    fun `foreign currencies are shown with the converted value`() =
        runDetailsTest {
            preferences.defaultCurrency.save("EUR")
            repository.insert(expense(currencyCode = "USD"))

            val details = open()
            assertEquals(CurrencyValue(10f, "USD"), details.price.original)
            assertEquals(CurrencyValue(20f, "EUR", isExchanged = true), details.price.converted)
            assertEquals(120f, details.yearlyPrice.original.value)
            assertEquals(CurrencyTotal(30.0, "USD"), details.paidSum?.original)
            assertEquals(60.0, details.paidSum?.converted?.value)
        }

    @Test
    fun `the default currency and currencies without a rate are not converted`() =
        runDetailsTest {
            preferences.defaultCurrency.save("EUR")
            repository.insert(expense(currencyCode = "SSP"))

            val details = open()
            assertNull(details.price.converted)
            assertNull(details.share)

            repository.update(expense(currencyCode = "EUR"))
            assertNull(viewModel?.details?.price?.converted)
            assertEquals(100f, viewModel?.details?.share?.percent)
        }

    @Test
    fun `the share compares active expenses and is hidden for archived ones`() =
        runDetailsTest {
            preferences.defaultCurrency.save("EUR")
            repository.insert(expense())
            repository.insert(expense(id = 2).copy(monthlyPrice = CurrencyValue(30f, "EUR")))

            assertEquals(ExpenseShare(25f, isIncomplete = false), open().share)

            repository.insert(expense(id = 3, currencyCode = "SSP"))
            assertEquals(ExpenseShare(25f, isIncomplete = true), viewModel?.details?.share)

            repository.archive(1, now.toEpochMilliseconds())
            assertNull(viewModel?.details?.share)
        }

    @Test
    fun `marking payments updates the total`() =
        runDetailsTest {
            repository.insert(expense().copy(requireManualConfirmation = true))
            val open = assertNotNull(open().payments)
            assertEquals(0, open.paid.count)
            assertEquals(3, open.openCount)

            var savedCount = 0
            val payment = open.payments.last()
            viewModel?.setPaid(payment.dateEpoch, isPaid = true) { savedCount++ }
            assertEquals(
                1,
                viewModel
                    ?.details
                    ?.payments
                    ?.paid
                    ?.count,
            )

            viewModel?.setPaid(payment.dateEpoch, isPaid = false) { savedCount++ }
            assertEquals(
                0,
                viewModel
                    ?.details
                    ?.payments
                    ?.paid
                    ?.count,
            )
            assertEquals(2, savedCount)
        }

    @Test
    fun `reminders fall back to the default and are empty when turned off`() =
        runDetailsTest {
            preferences.upcomingPaymentNotification.save(true)
            preferences.upcomingPaymentNotificationDaysAdvance.save(4)
            repository.insert(expense().copy(notifyForExpense = true))
            assertEquals(listOf(4), open().reminderDays)

            repository.update(
                expense().copy(
                    notifyForExpense = true,
                    reminders = listOf(Reminder(1, 7), Reminder(2, 1)),
                ),
            )
            assertEquals(listOf(1, 7), viewModel?.details?.reminderDays)

            preferences.upcomingPaymentNotification.save(false)
            assertEquals(emptyList(), viewModel?.details?.reminderDays)
        }

    @Test
    fun `a deleted expense is reported`() =
        runDetailsTest {
            repository.insert(expense())
            open()
            assertFalse(viewModel!!.isDeleted)

            repository.delete(expense())
            assertTrue(viewModel!!.isDeleted)
        }

    /** The view model checks the date forever, so runTest would never finish without cancelling it. */
    private fun runDetailsTest(testBody: suspend TestScope.() -> Unit) =
        runTest {
            try {
                testBody()
            } finally {
                viewModel?.viewModelScope?.cancel()
            }
        }

    private fun open(): ExpenseDetails {
        val viewModel =
            ExpenseDetailsViewModel(1, repository, TestExchangeRateProvider("SSP"), preferences) { now }
        this.viewModel = viewModel
        return assertNotNull(viewModel.details)
    }

    private fun expense(
        id: Int = 1,
        currencyCode: String = "EUR",
    ) = RecurringExpenseData(
        id = id,
        name = "Test",
        description = "",
        price = CurrencyValue(10f, currencyCode),
        monthlyPrice = CurrencyValue(10f, currencyCode),
        everyXRecurrence = 1,
        recurrence = Recurrence.Monthly,
        tags = emptyList(),
        firstPayment = LocalDate(2026, 1, 5).atStartOfDayIn(TimeZone.UTC),
        notifyForExpense = false,
    )
}
