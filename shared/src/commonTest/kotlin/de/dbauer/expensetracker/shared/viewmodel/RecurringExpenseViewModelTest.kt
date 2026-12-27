package de.dbauer.expensetracker.shared.viewmodel

import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.model.TestExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RecurringExpenseViewModelTest {
    private val repository = FakeExpenseRepository()
    private val preferences = FakeUserPreferencesRepository()
    private lateinit var viewModel: RecurringExpenseViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = RecurringExpenseViewModel(repository, TestExchangeRateProvider("SSP"), preferences)
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `converted expenses are part of the totals`() =
        runTest {
            insert(1, 10f, "EUR")
            insert(2, 5f, "USD")

            assertEquals(20f, viewModel.filteredMonthlyExpense)
            assertEquals(240f, viewModel.filteredYearlyExpense)
            assertEquals("~", viewModel.currencyPrefix)
            assertEquals("EUR", viewModel.totalCurrencyCode)
            assertFalse(viewModel.hasUnconvertedExpenses)
            assertTrue(viewModel.isTotalAvailable)
        }

    @Test
    fun `expense without exchange rate makes the total incomplete`() =
        runTest {
            insert(1, 10f, "EUR")
            insert(2, 5f, "SSP")

            assertEquals(10f, viewModel.filteredMonthlyExpense)
            assertEquals("", viewModel.currencyPrefix)
            assertTrue(viewModel.hasUnconvertedExpenses)
            assertTrue(viewModel.isTotalAvailable)
        }

    @Test
    fun `total is not available if no expense could be converted`() =
        runTest {
            preferences.defaultCurrency.save("SSP")
            insert(1, 10f, "EUR")

            assertEquals("", viewModel.currencyPrefix)
            assertTrue(viewModel.hasUnconvertedExpenses)
            assertFalse(viewModel.isTotalAvailable)
            assertEquals(CurrencyValue(10f, "EUR"), viewModel.filteredRecurringExpenseData.single().price)
        }

    @Test
    fun `total without expenses is available and follows the default currency`() =
        runTest {
            preferences.defaultCurrency.save("USD")

            assertEquals(0f, viewModel.filteredMonthlyExpense)
            assertEquals("USD", viewModel.totalCurrencyCode)
            assertFalse(viewModel.hasUnconvertedExpenses)
            assertTrue(viewModel.isTotalAvailable)
        }

    @Test
    fun `expense hidden by the search does not make the total incomplete`() =
        runTest {
            insert(1, 10f, "EUR")
            insert(2, 5f, "SSP")

            viewModel.onSearchQueryChanged("Expense 1")

            assertEquals(10f, viewModel.filteredMonthlyExpense)
            assertFalse(viewModel.hasUnconvertedExpenses)
        }

    @Test
    fun `about symbol is shown if converted prices are turned off`() =
        runTest {
            preferences.showConvertedCurrency.save(false)
            insert(1, 5f, "USD")

            assertEquals("~", viewModel.currencyPrefix)
            assertEquals(10f, viewModel.filteredMonthlyExpense)
        }

    private suspend fun insert(
        id: Int,
        price: Float,
        currencyCode: String,
    ) {
        repository.insert(
            RecurringExpenseData(
                id = id,
                name = "Expense $id",
                description = "",
                price = CurrencyValue(price, currencyCode),
                monthlyPrice = CurrencyValue(price, currencyCode),
                everyXRecurrence = 1,
                recurrence = Recurrence.Monthly,
                tags = emptyList(),
                firstPayment = null,
                notifyForExpense = false,
            ),
        )
    }
}
