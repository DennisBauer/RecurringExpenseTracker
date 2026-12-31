package de.dbauer.expensetracker.shared.viewmodel

import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.TagRingEntry
import de.dbauer.expensetracker.shared.model.TestExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RecurringExpenseViewModelTest {
    private val repository = FakeExpenseRepository()
    private val preferences = FakeUserPreferencesRepository()
    private lateinit var viewModel: RecurringExpenseViewModel

    private var now = LocalDate(2026, 3, 10).atTime(12, 0).toInstant(TimeZone.currentSystemDefault())
    private val phone = Tag("Phone", 0xFF22D3EE, id = 1)
    private val streaming = Tag("Streaming", 0xFFF87171, id = 2)

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = RecurringExpenseViewModel(repository, TestExchangeRateProvider("SSP"), preferences) { now }
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `converted expenses are part of the totals`() =
        runHomeTest {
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
        runHomeTest {
            insert(1, 10f, "EUR")
            insert(2, 5f, "SSP")

            assertEquals(10f, viewModel.filteredMonthlyExpense)
            assertEquals("", viewModel.currencyPrefix)
            assertTrue(viewModel.hasUnconvertedExpenses)
            assertTrue(viewModel.isTotalAvailable)
        }

    @Test
    fun `total is not available if no expense could be converted`() =
        runHomeTest {
            preferences.defaultCurrency.save("SSP")
            insert(1, 10f, "EUR")

            assertEquals("", viewModel.currencyPrefix)
            assertTrue(viewModel.hasUnconvertedExpenses)
            assertFalse(viewModel.isTotalAvailable)
            val shownExpense = viewModel.filteredExpenses.single().expense
            assertEquals(CurrencyValue(10f, "EUR"), shownExpense.price)
        }

    @Test
    fun `total without expenses is available and follows the default currency`() =
        runHomeTest {
            preferences.defaultCurrency.save("USD")

            assertEquals(0f, viewModel.filteredMonthlyExpense)
            assertEquals("USD", viewModel.totalCurrencyCode)
            assertFalse(viewModel.hasUnconvertedExpenses)
            assertTrue(viewModel.isTotalAvailable)
        }

    @Test
    fun `expense hidden by the search does not make the total incomplete`() =
        runHomeTest {
            insert(1, 10f, "EUR")
            insert(2, 5f, "SSP")

            viewModel.onSearchQueryChanged("Expense 1")

            assertEquals(10f, viewModel.filteredMonthlyExpense)
            assertFalse(viewModel.hasUnconvertedExpenses)
        }

    @Test
    fun `about symbol is shown if converted prices are turned off`() =
        runHomeTest {
            preferences.showConvertedCurrency.save(false)
            insert(1, 5f, "USD")

            assertEquals("~", viewModel.currencyPrefix)
            assertEquals(10f, viewModel.filteredMonthlyExpense)
        }

    @Test
    fun `selected tag counts an expense with several tags only partly`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone, streaming))
            insert(2, 5f, "EUR", tags = listOf(streaming))
            insert(3, 7f, "EUR", tags = listOf(phone))

            viewModel.onTagClick(streaming)

            assertEquals(streaming, viewModel.selectedEntry?.tag)
            assertEquals(48, viewModel.selectedEntry?.percent)
            assertEquals(listOf(1, 2), shownIds())
            assertEquals(CurrencyValue(15f, "EUR"), viewModel.filteredExpenses.first().countsAs)
            assertNull(viewModel.filteredExpenses.last().countsAs)
            assertEquals(20f, viewModel.filteredMonthlyExpense)
            assertEquals(240f, viewModel.filteredYearlyExpense)
        }

    @Test
    fun `second click on a tag shows all expenses again`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone, streaming))
            insert(2, 5f, "EUR", tags = listOf(phone))

            viewModel.onTagClick(streaming)
            viewModel.onTagClick(streaming)

            assertNull(viewModel.selectedEntry)
            assertEquals(listOf(1, 2), shownIds())
            assertTrue(viewModel.filteredExpenses.all { it.countsAs == null })
            assertEquals(35f, viewModel.filteredMonthlyExpense)
        }

    @Test
    fun `click on the ring switches between percentages and amounts`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))
            insert(2, 5f, "EUR", tags = listOf(streaming))
            viewModel.onTagClick(streaming)
            assertFalse(viewModel.showTagAmounts)

            viewModel.onRingClick()

            assertTrue(viewModel.showTagAmounts)
            assertEquals(streaming, viewModel.selectedEntry?.tag)

            viewModel.onRingClick()

            assertFalse(viewModel.showTagAmounts)
        }

    @Test
    fun `fast clicks on the ring all count while saving is slow`() =
        runHomeTest {
            viewModel.viewModelScope.cancel()
            val fastPreference = preferences.showTagAmounts
            val slowPreferences =
                object : IUserPreferencesRepository by preferences {
                    override val showTagAmounts =
                        object : IUserPreferencesRepository.IPreference<Boolean> by fastPreference {
                            override suspend fun save(value: Boolean) {
                                delay(100.milliseconds)
                                fastPreference.save(value)
                            }
                        }
                }
            viewModel =
                RecurringExpenseViewModel(repository, TestExchangeRateProvider("SSP"), slowPreferences) { now }

            viewModel.onRingClick()
            assertTrue(viewModel.showTagAmounts)
            viewModel.onRingClick()
            assertFalse(viewModel.showTagAmounts)

            // Only the first click is saved.
            advanceTimeBy(150.milliseconds)
            assertTrue(fastPreference.get().first())
            assertFalse(viewModel.showTagAmounts)

            advanceTimeBy(100.milliseconds)
            assertFalse(fastPreference.get().first())
            assertFalse(viewModel.showTagAmounts)

            // Changes from elsewhere, like a restored backup, still arrive.
            fastPreference.save(true)
            assertTrue(viewModel.showTagAmounts)
        }

    @Test
    fun `amounts are still shown after a restart`() =
        runHomeTest {
            viewModel.onRingClick()
            viewModel.viewModelScope.cancel()

            viewModel = RecurringExpenseViewModel(repository, TestExchangeRateProvider("SSP"), preferences) { now }

            assertTrue(viewModel.showTagAmounts)
        }

    @Test
    fun `expenses without a tag can be selected`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))
            insert(2, 10f, "EUR")

            viewModel.onTagClick(null)

            assertEquals(TagRingEntry.Single::class, viewModel.selectedEntry?.let { it::class })
            assertNull(viewModel.selectedEntry?.tag)
            assertEquals(listOf(2), shownIds())
            assertEquals(10f, viewModel.filteredMonthlyExpense)

            viewModel.clearTagSelection()

            assertEquals(listOf(1, 2), shownIds())
        }

    @Test
    fun `tag inside of other can be selected`() =
        runHomeTest {
            val tags = (1..5).map { Tag("Tag $it", 0xFF000000, id = it) }
            tags.forEach { insert(it.id, 100f - it.id, "EUR", tags = listOf(it)) }

            viewModel.onTagClick(tags.last())

            assertTrue(viewModel.ringEntries.last() is TagRingEntry.Other)
            assertEquals(tags.last(), viewModel.selectedEntry?.tag)
            assertEquals(listOf(5), shownIds())
        }

    @Test
    fun `search only finds expenses of the selected tag`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone, streaming))
            insert(2, 5f, "EUR", tags = listOf(streaming))
            insert(3, 7f, "EUR", tags = listOf(phone))
            val ringEntries = viewModel.ringEntries

            viewModel.onTagClick(streaming)
            viewModel.onSearchQueryChanged("phone")

            assertEquals(listOf(1), shownIds())
            assertEquals(15f, viewModel.filteredMonthlyExpense)
            assertEquals(ringEntries, viewModel.ringEntries)

            viewModel.onSearchQueryChanged("nothing")

            assertEquals(emptyList(), shownIds())
            assertEquals(0f, viewModel.filteredMonthlyExpense)
            assertTrue(viewModel.isTotalAvailable)
            assertTrue(viewModel.hasExpenses)
            assertEquals(streaming, viewModel.selectedEntry?.tag)
        }

    @Test
    fun `selected tag is kept in the archive if it is used there`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))
            insert(2, 5f, "EUR", tags = listOf(phone), archivedDate = now)

            viewModel.onTagClick(phone)
            viewModel.setShowArchived(true)

            assertEquals(phone, viewModel.selectedEntry?.tag)
            assertEquals(listOf(2), shownIds())
            assertEquals(HomePaymentInfo.Archived(now), viewModel.filteredExpenses.single().payment)
        }

    @Test
    fun `selected tag ends in the archive if it is not used there`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))
            insert(2, 5f, "EUR", tags = listOf(streaming), archivedDate = now)

            viewModel.onTagClick(phone)
            viewModel.setShowArchived(true)

            assertNull(viewModel.selectedEntry)
            assertEquals(listOf(2), shownIds())

            viewModel.setShowArchived(false)

            assertNull(viewModel.selectedEntry)
        }

    @Test
    fun `selected tag ends if no expense uses it anymore`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))
            insert(2, 5f, "EUR", tags = listOf(streaming))

            viewModel.onTagClick(streaming)
            insert(2, 5f, "EUR")

            assertNull(viewModel.selectedEntry)
            assertEquals(listOf(1, 2), shownIds())
        }

    @Test
    fun `selected tag stays selected if it is renamed`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))

            viewModel.onTagClick(phone)
            insert(1, 30f, "EUR", tags = listOf(phone.copy(title = "Mobile")))

            assertEquals("Mobile", viewModel.selectedEntry?.tag?.title)
        }

    @Test
    fun `ring is converted if converted prices are turned off`() =
        runHomeTest {
            preferences.showConvertedCurrency.save(false)
            insert(1, 10f, "USD", tags = listOf(phone, streaming))
            insert(2, 20f, "EUR", tags = listOf(phone))

            viewModel.onTagClick(phone)

            assertEquals(75, viewModel.selectedEntry?.percent)
            assertEquals(30f, viewModel.filteredMonthlyExpense)
            assertEquals("~", viewModel.currencyPrefix)
            val dollarExpense = viewModel.filteredExpenses.single { it.expense.id == 1 }
            assertEquals(CurrencyValue(10f, "USD"), dollarExpense.expense.monthlyPrice)
            assertEquals(CurrencyValue(5f, "USD"), dollarExpense.countsAs)
        }

    @Test
    fun `missing exchange rate only matters for the selected tag`() =
        runHomeTest {
            insert(1, 30f, "EUR", tags = listOf(phone))
            insert(2, 5f, "EUR", tags = listOf(streaming))
            insert(3, 5f, "SSP", tags = listOf(streaming))

            assertTrue(viewModel.hasUnconvertedExpenses)

            viewModel.onTagClick(phone)
            assertFalse(viewModel.hasUnconvertedExpenses)

            viewModel.onTagClick(streaming)
            assertTrue(viewModel.hasUnconvertedExpenses)
            assertEquals(5f, viewModel.filteredMonthlyExpense)
        }

    @Test
    fun `list without expenses is loaded but empty`() =
        runHomeTest {
            assertFalse(viewModel.isLoading)
            assertFalse(viewModel.hasExpenses)
            assertEquals(emptyList(), viewModel.ringEntries)
        }

    @Test
    fun `automatic payment is shown as due until the day is over`() =
        runHomeTest {
            insert(1, 10f, "EUR", firstPayment = LocalDate(2026, 1, 10))

            assertEquals(HomePaymentInfo.Due(0, requiresConfirmation = false), shownPayment())

            now = LocalDate(2026, 3, 11).atTime(0, 1).toInstant(TimeZone.currentSystemDefault())
            advanceTimeBy(2.minutes)

            assertEquals(HomePaymentInfo.Due(30, requiresConfirmation = false), shownPayment())
        }

    @Test
    fun `manual payment is due today until it is marked as paid`() =
        runHomeTest {
            insert(1, 10f, "EUR", firstPayment = LocalDate(2026, 3, 10), isManual = true)

            assertEquals(HomePaymentInfo.Due(0, requiresConfirmation = true), shownPayment())
            assertEquals(false, (shownPayment() as HomePaymentInfo.Due).isOverdue)

            markAsPaid(LocalDate(2026, 3, 10))

            assertEquals(HomePaymentInfo.Due(31, requiresConfirmation = true), shownPayment())
        }

    @Test
    fun `oldest open payment decides how long an expense is overdue`() =
        runHomeTest {
            insert(1, 10f, "EUR", firstPayment = LocalDate(2026, 1, 9), isManual = true)
            markAsPaid(LocalDate(2026, 1, 9))

            assertEquals(HomePaymentInfo.Due(-29, requiresConfirmation = true), shownPayment())
            assertEquals(true, (shownPayment() as HomePaymentInfo.Due).isOverdue)

            markAsPaid(LocalDate(2026, 2, 9))

            assertEquals(HomePaymentInfo.Due(-1, requiresConfirmation = true), shownPayment())
        }

    @Test
    fun `no payment is shown without a first payment or after the end date`() =
        runHomeTest {
            insert(1, 10f, "EUR")
            assertNull(shownPayment())

            insert(1, 10f, "EUR", firstPayment = LocalDate(2026, 1, 9), endDate = LocalDate(2026, 3, 1))
            assertNull(shownPayment())
        }

    /** Stops the endless check for a new day, because the test would wait for it. */
    private fun runHomeTest(testBody: suspend TestScope.() -> Unit) =
        runTest {
            try {
                testBody()
            } finally {
                viewModel.viewModelScope.cancel()
            }
        }

    private fun shownIds() = viewModel.filteredExpenses.map { it.expense.id }

    private fun shownPayment() = viewModel.filteredExpenses.single().payment

    private suspend fun markAsPaid(day: LocalDate) =
        repository.markAsPaid(1, day.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())

    private suspend fun insert(
        id: Int,
        price: Float,
        currencyCode: String,
        tags: List<Tag> = emptyList(),
        firstPayment: LocalDate? = null,
        endDate: LocalDate? = null,
        archivedDate: Instant? = null,
        isManual: Boolean = false,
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
                tags = tags,
                firstPayment = firstPayment?.atStartOfDayIn(TimeZone.UTC),
                notifyForExpense = false,
                requireManualConfirmation = isManual,
                endDate = endDate?.atStartOfDayIn(TimeZone.UTC),
                archivedDate = archivedDate,
            ),
        )
    }
}
