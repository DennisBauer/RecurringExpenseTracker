package de.dbauer.expensetracker.shared.viewmodel

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.TagRingEntry
import de.dbauer.expensetracker.shared.model.TestExchangeRateProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class TagsScreenViewModelTest {
    private val repository = FakeExpenseRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val exchangeRateProvider = TestExchangeRateProvider("SSP")
    private lateinit var viewModel: TagsScreenViewModel

    private val phone = Tag("Phone", 0xFF22D3EE, id = 1)
    private val streaming = Tag("Streaming", 0xFFF87171, id = 2)

    @BeforeTest
    fun setup() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        viewModel =
            TagsScreenViewModel(repository, exchangeRateProvider, preferences, CoroutineScope(dispatcher))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `nothing is loaded before the screen is visible`() {
        assertNull(viewModel.tags.value)
    }

    @Test
    fun `without tags the list is empty`() =
        runTagsTest {
            repository.delete(phone)
            repository.delete(streaming)
            assertEquals(emptyList(), viewModel.tags.value)
        }

    @Test
    fun `tags are sorted by title and an expense is split between them`() =
        runTagsTest {
            insert(1, 10f, "EUR", streaming, phone)
            insert(2, 20f, "EUR", streaming)
            insert(3, 99f, "EUR")

            assertEquals(
                listOf(
                    TagWithUsage(phone, 1, CurrencyTotal(5.0, "EUR"), isIncomplete = false),
                    TagWithUsage(streaming, 2, CurrencyTotal(25.0, "EUR"), isIncomplete = false),
                ),
                viewModel.tags.value,
            )
        }

    @Test
    fun `archived expenses do not count`() =
        runTagsTest {
            insert(1, 10f, "EUR", phone)
            repository.archive(1, 0L)

            assertEquals(TagWithUsage(phone, 0, CurrencyTotal(0.0, "EUR"), isIncomplete = false), usage(phone))
        }

    @Test
    fun `an expense without an exchange rate is counted but not part of the cost`() =
        runTagsTest {
            insert(1, 10f, "EUR", phone)
            insert(2, 5f, "SSP", phone)
            insert(3, 5f, "SSP", streaming)

            assertEquals(TagWithUsage(phone, 2, CurrencyTotal(10.0, "EUR"), isIncomplete = true), usage(phone))
            assertEquals(TagWithUsage(streaming, 1, null, isIncomplete = true), usage(streaming))
        }

    @Test
    fun `the cost follows the default currency`() =
        runTagsTest {
            insert(1, 10f, "EUR", phone)
            preferences.defaultCurrency.save("USD")

            assertEquals(CurrencyTotal(20.0, "USD", isExchanged = true), usage(phone)?.monthlyCost)
        }

    @Test
    fun `the cost is the same as in the ring on the home screen`() =
        runTagsTest {
            insert(1, 10f, "EUR", phone, streaming)
            insert(2, 7f, "USD", streaming)
            val home = RecurringExpenseViewModel(repository, exchangeRateProvider, preferences)

            val ringCosts =
                home.ringEntries.filterIsInstance<TagRingEntry.Single>().map { it.tag to it.monthlyCost }
            home.viewModelScope.cancel()
            val tagCosts =
                viewModel.tags.value
                    .orEmpty()
                    .map { it.tag to it.monthlyCost }
            assertEquals<Set<Any>>(ringCosts.toSet(), tagCosts.toSet())
        }

    @Test
    fun `a deletion can be undone at any time until it is confirmed`() =
        runTagsTest {
            viewModel.onDeleteTag(phone)
            assertNull(usage(phone))

            advanceTimeBy(5.minutes)
            assertEquals(listOf(phone, streaming), repository.allTags.first())

            viewModel.onUndoDeleteTag(phone)
            // The snackbar is gone after that as well.
            viewModel.onConfirmDeleteTag(phone)
            assertEquals(phone, usage(phone)?.tag)
            assertEquals(listOf(phone, streaming), repository.allTags.first())
        }

    @Test
    fun `a confirmed deletion can not be undone`() =
        runTagsTest {
            viewModel.onDeleteTag(phone)
            viewModel.onConfirmDeleteTag(phone)
            viewModel.onUndoDeleteTag(phone)

            assertNull(usage(phone))
            assertEquals(listOf(streaming), repository.allTags.first())
        }

    @Test
    fun `two deletions in a row are independent`() =
        runTagsTest {
            viewModel.onDeleteTag(phone)
            viewModel.onDeleteTag(streaming)
            assertEquals(emptyList(), viewModel.tags.value)

            viewModel.onConfirmDeleteTag(phone)
            viewModel.onUndoDeleteTag(streaming)
            assertEquals(listOf(streaming), viewModel.tags.value?.map { it.tag })
            assertEquals(listOf(streaming), repository.allTags.first())
        }

    @Test
    fun `leaving the screen deletes the tag`() =
        runTagsTest {
            val store = ViewModelStore()
            store.put("tags", viewModel)
            viewModel.onDeleteTag(phone)
            store.clear()

            assertEquals(listOf(streaming), repository.allTags.first())
        }

    private fun usage(tag: Tag) = viewModel.tags.value?.firstOrNull { it.tag == tag }

    private suspend fun insert(
        id: Int,
        monthlyPrice: Float,
        currencyCode: String,
        vararg tags: Tag,
    ) {
        repository.insert(
            RecurringExpenseData(
                id = id,
                name = "Expense $id",
                description = "",
                price = CurrencyValue(monthlyPrice, currencyCode),
                monthlyPrice = CurrencyValue(monthlyPrice, currencyCode),
                everyXRecurrence = 1,
                recurrence = Recurrence.Monthly,
                tags = tags.toList(),
                firstPayment = null,
                notifyForExpense = false,
                reminders = emptyList(),
            ),
        )
    }

    private fun runTagsTest(test: suspend TestScope.() -> Unit) =
        runTest {
            preferences.defaultCurrency.save("EUR")
            repository.insert(phone)
            repository.insert(streaming)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.tags.collect {} }
            test()
            viewModel.viewModelScope.cancel()
        }
}
