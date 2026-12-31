package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.snapshots.Snapshot
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceChange
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurrencePreset
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.FakeCurrencyProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class EditRecurringExpenseViewModelTest {
    private lateinit var expenseRepository: FakeExpenseRepository
    private lateinit var userPreferencesRepository: FakeUserPreferencesRepository
    private lateinit var currencyProvider: FakeCurrencyProvider
    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate(2026, 3, 10)

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        expenseRepository = FakeExpenseRepository(today)
        userPreferencesRepository = FakeUserPreferencesRepository()
        currencyProvider = FakeCurrencyProvider()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a new price applies from the next payment and keeps the previous one`() =
        runTest {
            val viewModel = openWithPrice(PriceHistory(10f))
            assertNull(viewModel.priceChangeInput)

            viewModel.priceState = "12"
            assertEquals(PriceChangeInput(LocalDate(2026, 4, 1), false, null, null), viewModel.priceChangeInput)
            assertEquals(12f, viewModel.preview?.monthlyPrice?.value)
            assertEquals(
                PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 4, 1), 12f))),
                saveHistory(viewModel),
            )
            assertEquals(10f, expenseRepository.getRecurringExpenseById(1)?.price?.value)
        }

    @Test
    fun `without a first payment a chosen change starts today`() =
        runTest {
            val viewModel = openWithPrice(PriceHistory(10f), firstPayment = null)
            viewModel.priceState = "12"
            assertEquals(PriceChangeInput(today, true, null, null), viewModel.priceChangeInput)

            viewModel.onSelectPriceCorrection(false)
            assertEquals(PriceHistory(10f, listOf(PriceChange(today, 12f))), saveHistory(viewModel))
        }

    @Test
    fun `before the first payment the price is corrected`() =
        runTest {
            val viewModel = openWithPrice(PriceHistory(10f), firstPayment = LocalDate(2026, 5, 1))
            viewModel.priceState = "12"
            assertEquals(true, viewModel.priceChangeInput?.isCorrection)
            assertEquals(PriceHistory(12f), saveHistory(viewModel))
        }

    @Test
    fun `a correction only changes the price of today`() =
        runTest {
            val february = PriceChange(LocalDate(2026, 2, 1), 11f)
            val june = PriceChange(LocalDate(2026, 6, 1), 15f)
            val viewModel = openWithPrice(PriceHistory(10f, listOf(february, june)))
            assertEquals("11", viewModel.priceState.take(2))
            assertEquals(june, viewModel.nextPriceChange)

            viewModel.priceState = "12"
            viewModel.onSelectPriceCorrection(true)
            assertEquals(
                PriceChangeInput(LocalDate(2026, 4, 1), true, february.startDate, june.startDate),
                viewModel.priceChangeInput,
            )
            assertEquals(PriceHistory(10f, listOf(february.copy(price = 12f), june)), saveHistory(viewModel))
        }

    @Test
    fun `a change on the date of another one replaces it`() =
        runTest {
            val april = PriceChange(LocalDate(2026, 4, 1), 15f)
            val viewModel = openWithPrice(PriceHistory(10f, listOf(april)))
            viewModel.priceState = "12"
            assertNull(viewModel.nextPriceChange)
            assertEquals(PriceHistory(10f, listOf(april.copy(price = 12f))), saveHistory(viewModel))
        }

    @Test
    fun `the hint shows the price after the chosen date`() =
        runTest {
            val april = PriceChange(LocalDate(2026, 4, 1), 12f)
            val june = PriceChange(LocalDate(2026, 6, 1), 15f)
            val viewModel = openWithPrice(PriceHistory(10f, listOf(april, june)))
            viewModel.priceState = "14"
            viewModel.onSelectPriceStartDate(LocalDate(2026, 5, 1))
            assertEquals(june, viewModel.nextPriceChange)
        }

    @Test
    fun `a chosen date is kept and shows the price that follows`() =
        runTest {
            val february = PriceChange(LocalDate(2026, 2, 1), 11f)
            val viewModel = openWithPrice(PriceHistory(10f, listOf(february)))
            viewModel.priceState = "12"
            viewModel.onSelectPriceStartDate(LocalDate(2026, 1, 15))
            assertEquals(february, viewModel.nextPriceChange)
            assertEquals(
                PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 1, 15), 12f), february)),
                saveHistory(viewModel),
            )
        }

    @Test
    fun `the prices stay if something else is changed`() =
        runTest {
            val history = PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 6, 1), 15f)))
            val viewModel = openWithPrice(history)
            val savedPrice = viewModel.priceState
            viewModel.priceState = "12"
            viewModel.priceState = savedPrice
            assertNull(viewModel.priceChangeInput)

            viewModel.selectedCurrencyOption =
                viewModel.availableCurrencyOptions.first { it.currencyCode == "EUR" }
            assertEquals(history, saveHistory(viewModel))
            assertEquals(CurrencyValue(10f, "EUR"), expenseRepository.getRecurringExpenseById(1)?.price)
        }

    @Test
    fun `the price of today can apply again from a chosen date on`() =
        runTest {
            val april = PriceChange(LocalDate(2026, 4, 1), 12f)
            val may = LocalDate(2026, 5, 1)
            val viewModel = openWithPrice(PriceHistory(10f, listOf(april)))
            val savedPrice = viewModel.priceState
            viewModel.priceState = "11"
            viewModel.onSelectPriceStartDate(may)
            viewModel.priceState = savedPrice
            Snapshot.sendApplyNotifications()
            advanceUntilIdle()
            assertTrue(viewModel.hasUnsavedChanges)
            assertEquals(PriceHistory(10f, listOf(april, PriceChange(may, 10f))), saveHistory(viewModel))
        }

    @Test
    fun `the choice stays if the new price already applies on the chosen date`() =
        runTest {
            val viewModel = openWithPrice(PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 4, 1), 12f))))
            viewModel.priceState = "12"
            viewModel.onSelectPriceStartDate(LocalDate(2026, 5, 1))
            assertEquals(LocalDate(2026, 5, 1), viewModel.priceChangeInput?.startDate)
        }

    @Test
    fun `prices that a sync changed meanwhile are kept`() =
        runTest {
            val synced = PriceChange(LocalDate(2026, 6, 1), 15f)
            val unchanged = openWithPrice(PriceHistory(10f))
            expenseRepository.updatePriceHistory(1) { it.withChange(synced) }
            unchanged.nameState = "Fitness"
            assertEquals(PriceHistory(10f, listOf(synced)), saveHistory(unchanged))

            val changed = openWithPrice(PriceHistory(10f))
            expenseRepository.updatePriceHistory(1) { it.withChange(synced) }
            changed.priceState = "12"
            assertEquals(
                PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 4, 1), 12f), synced)),
                saveHistory(changed),
            )
        }

    @Test
    fun `prices that a sync changes during the question about earlier payments are kept`() =
        runTest {
            val synced = PriceChange(LocalDate(2026, 6, 1), 15f)
            val viewModel = openWithPrice(PriceHistory(10f))
            viewModel.requireManualConfirmation = true
            viewModel.updateExpense {}
            advanceUntilIdle()
            assertTrue(viewModel.openEarlierPayments.isNotEmpty())

            expenseRepository.updatePriceHistory(1) { it.withChange(synced) }
            viewModel.saveWithEarlierPayments(arePaid = true)
            advanceUntilIdle()
            val saved = expenseRepository.getRecurringExpenseById(1)
            assertEquals(PriceHistory(10f, listOf(synced)), saved?.priceHistory)
            assertEquals(true, saved?.requireManualConfirmation)
        }

    @Test
    fun `a correction changes the price that was shown`() =
        runTest {
            val synced = PriceChange(today, 15f)
            val viewModel = openWithPrice(PriceHistory(10f))
            viewModel.priceState = "9"
            viewModel.onSelectPriceCorrection(true)
            expenseRepository.updatePriceHistory(1) { it.withChange(synced) }
            assertEquals(PriceHistory(9f, listOf(synced)), saveHistory(viewModel))
        }

    @Test
    fun `a correction still changes the shown price after midnight`() =
        runTest {
            var currentDate = LocalDate(2026, 3, 31)
            val april = PriceChange(LocalDate(2026, 4, 1), 12f)
            expenseRepository.insert(
                expenseToDuplicate.withPriceHistory(PriceHistory(10f, listOf(april)), currentDate),
            )
            val viewModel = createEditViewModel(getToday = { currentDate })
            advanceUntilIdle()
            backgroundScope.launch { viewModel.keepPreviewUpToDate() }
            viewModel.priceState = "9"
            viewModel.onSelectPriceCorrection(true)
            runCurrent()

            currentDate = april.startDate
            advanceTimeBy(2.minutes)
            assertNull(viewModel.priceChangeInput?.correctedSince)
            assertEquals(april.startDate, viewModel.priceChangeInput?.correctedUntil)
            viewModel.updateExpense {}
            runCurrent()
            val saved = expenseRepository.getRecurringExpenseById(1)
            assertEquals(PriceHistory(9f, listOf(april)), saved?.priceHistory)
        }

    @Test
    fun `an untouched price is no change when another one starts at midnight`() =
        runTest {
            var currentDate = LocalDate(2026, 3, 31)
            val history = PriceHistory(10f, listOf(PriceChange(LocalDate(2026, 4, 1), 12f)))
            expenseRepository.insert(expenseToDuplicate.withPriceHistory(history, currentDate))
            val viewModel = createEditViewModel(getToday = { currentDate })
            advanceUntilIdle()
            backgroundScope.launch { viewModel.keepPreviewUpToDate() }
            runCurrent()

            currentDate = LocalDate(2026, 4, 1)
            advanceTimeBy(2.minutes)
            assertNull(viewModel.priceChangeInput)
            viewModel.updateExpense {}
            runCurrent()
            assertEquals(history, expenseRepository.getRecurringExpenseById(1)?.priceHistory)
        }

    @Test
    fun `a duplicate only gets the price of today`() =
        runTest {
            val history =
                PriceHistory(8f, listOf(PriceChange(today, 10f), PriceChange(LocalDate(2026, 6, 1), 15f)))
            expenseRepository.insert(expenseToDuplicate.withPriceHistory(history, today))
            val viewModel = createDuplicateViewModel()
            advanceUntilIdle()
            viewModel.priceState = "12"
            assertNull(viewModel.priceChangeInput)
            viewModel.updateExpense {}
            advanceUntilIdle()
            assertEquals(PriceHistory(12f), expenseRepository.getRecurringExpenseById(0)?.priceHistory)
        }

    private suspend fun TestScope.openWithPrice(
        history: PriceHistory,
        firstPayment: LocalDate? = LocalDate(2026, 1, 1),
    ): EditRecurringExpenseViewModel {
        expenseRepository.insert(
            expenseToDuplicate
                .copy(firstPayment = firstPayment?.atStartOfDayIn(TimeZone.UTC))
                .withPriceHistory(history, today),
        )
        return createEditViewModel().also { advanceUntilIdle() }
    }

    private suspend fun TestScope.saveHistory(viewModel: EditRecurringExpenseViewModel): PriceHistory? {
        viewModel.updateExpense {}
        advanceUntilIdle()
        return expenseRepository.getRecurringExpenseById(1)?.priceHistory
    }

    @Test
    fun `new expense has default reminder when notifications enabled`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            assertTrue(viewModel.notifyForExpense)
            assertEquals(1, viewModel.reminders.size)
            assertEquals(3, viewModel.reminders[0].daysBeforePayment) // Default is 3 days
        }

    @Test
    fun `onNotifyForExpenseChange enables notifications and adds default reminder`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // Disable notifications
            viewModel.onNotifyForExpenseChange(false)

            assertFalse(viewModel.notifyForExpense)
            assertEquals(0, viewModel.reminders.size)

            // Re-enable notifications
            viewModel.onNotifyForExpenseChange(true)

            assertTrue(viewModel.notifyForExpense)
            assertEquals(1, viewModel.reminders.size)
            assertEquals(3, viewModel.reminders[0].daysBeforePayment)
        }

    @Test
    fun `onNotifyForExpenseChange restores previous reminders when re-enabled`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // Add multiple reminders
            viewModel.addReminder(7)
            viewModel.addReminder(14)

            assertEquals(3, viewModel.reminders.size)

            // Disable notifications (should store reminders)
            viewModel.onNotifyForExpenseChange(false)
            assertEquals(0, viewModel.reminders.size)

            // Re-enable notifications (should restore stored reminders)
            viewModel.onNotifyForExpenseChange(true)

            assertEquals(3, viewModel.reminders.size)
            assertTrue(viewModel.reminders.any { it.daysBeforePayment == 3 })
            assertTrue(viewModel.reminders.any { it.daysBeforePayment == 7 })
            assertTrue(viewModel.reminders.any { it.daysBeforePayment == 14 })
        }

    @Test
    fun `addReminder adds new reminder with specified days`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.addReminder(5)

            assertTrue(viewModel.reminders.any { it.daysBeforePayment == 5 })
            assertEquals(2, viewModel.reminders.size) // Default + new one
        }

    @Test
    fun `addReminder prevents duplicate days before payment`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            val initialSize = viewModel.reminders.size

            // Try to add a reminder with the same days as default
            viewModel.addReminder(3)

            // Size should not change because duplicate is prevented
            assertEquals(initialSize, viewModel.reminders.size)
        }

    @Test
    fun `removeReminder removes reminder by id`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.addReminder(7)
            viewModel.addReminder(14)

            val initialSize = viewModel.reminders.size
            assertEquals(3, initialSize)

            // Remove the first reminder (should be day 3 after sorting)
            viewModel.removeReminder(viewModel.reminders[0].id)

            assertEquals(2, viewModel.reminders.size)
            assertTrue(viewModel.reminders.any { it.daysBeforePayment == 7 })
            assertTrue(viewModel.reminders.any { it.daysBeforePayment == 14 })
        }

    @Test
    fun `reminders are sorted by daysBeforePayment`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // Add reminders in non-sorted order
            viewModel.addReminder(14)
            viewModel.addReminder(1)
            viewModel.addReminder(7)

            // The in-memory list is not sorted (maintains insertion order)
            val remindersBeforeSave = viewModel.reminders
            assertEquals(4, remindersBeforeSave.size) // 3 (default) + 3 added
            assertEquals(3, remindersBeforeSave[0].daysBeforePayment) // Default reminder
            assertEquals(14, remindersBeforeSave[1].daysBeforePayment)
            assertEquals(1, remindersBeforeSave[2].daysBeforePayment)
            assertEquals(7, remindersBeforeSave[3].daysBeforePayment)

            // Set required fields
            viewModel.nameState = "Test Expense"
            viewModel.priceState = "100"

            // Save the expense - this should sort the reminders
            var saveSuccessful = false
            viewModel.updateExpense { successful ->
                saveSuccessful = successful
            }
            advanceUntilIdle()

            assertTrue(saveSuccessful)

            // Load the expense in a new ViewModel - reminders should be sorted when loaded from DB
            val savedExpenses = expenseRepository.allRecurringExpenses.first()
            assertEquals(1, savedExpenses.size)
            val savedExpenseId = savedExpenses[0].id

            val loadedViewModel =
                EditRecurringExpenseViewModel(
                    expenseId = savedExpenseId,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // When loaded from database, reminders are sorted
            val loadedReminders = loadedViewModel.reminders
            assertEquals(4, loadedReminders.size)
            assertEquals(1, loadedReminders[0].daysBeforePayment)
            assertEquals(3, loadedReminders[1].daysBeforePayment)
            assertEquals(7, loadedReminders[2].daysBeforePayment)
            assertEquals(14, loadedReminders[3].daysBeforePayment)
        }

    @Test
    fun `editing existing expense loads reminders correctly`() =
        runTest {
            val existingExpense =
                RecurringExpenseData(
                    id = 1,
                    name = "Test Expense",
                    description = "Test Description",
                    price = CurrencyValue(100f, "USD"),
                    monthlyPrice = CurrencyValue(100f, "USD"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = null,
                    notifyForExpense = true,
                    reminders =
                        listOf(
                            Reminder(id = 1, daysBeforePayment = 5),
                            Reminder(id = 2, daysBeforePayment = 10),
                        ),
                )

            expenseRepository.insert(existingExpense)

            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = 1,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            assertEquals(2, viewModel.reminders.size)
            assertEquals(5, viewModel.reminders[0].daysBeforePayment)
            assertEquals(10, viewModel.reminders[1].daysBeforePayment)
            assertTrue(viewModel.notifyForExpense)
        }

    @Test
    fun `editing expense with notifications enabled but no reminders shows default`() =
        runTest {
            val existingExpense =
                RecurringExpenseData(
                    id = 1,
                    name = "Test Expense",
                    description = "Test Description",
                    price = CurrencyValue(100f, "USD"),
                    monthlyPrice = CurrencyValue(100f, "USD"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = null,
                    notifyForExpense = true,
                    reminders = emptyList(),
                )

            expenseRepository.insert(existingExpense)

            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = 1,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // Should show the global default reminder
            assertEquals(1, viewModel.reminders.size)
            assertEquals(3, viewModel.reminders[0].daysBeforePayment)
            assertTrue(viewModel.notifyForExpense)
        }

    @Test
    fun `editing expense with notifications disabled has no reminders`() =
        runTest {
            val existingExpense =
                RecurringExpenseData(
                    id = 1,
                    name = "Test Expense",
                    description = "Test Description",
                    price = CurrencyValue(100f, "USD"),
                    monthlyPrice = CurrencyValue(100f, "USD"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = null,
                    notifyForExpense = false,
                    reminders = emptyList(),
                )

            expenseRepository.insert(existingExpense)

            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = 1,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            assertEquals(0, viewModel.reminders.size)
            assertFalse(viewModel.notifyForExpense)
        }

    @Test
    fun `another currency of a new expense is an unsaved change`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            assertFalse(viewModel.hasUnsavedChanges)

            val preselected = viewModel.selectedCurrencyOption
            viewModel.selectedCurrencyOption = viewModel.availableCurrencyOptions.first { it != preselected }
            Snapshot.sendApplyNotifications()
            advanceUntilIdle()
            assertTrue(viewModel.hasUnsavedChanges)

            viewModel.selectedCurrencyOption = preselected
            Snapshot.sendApplyNotifications()
            advanceUntilIdle()
            assertFalse(viewModel.hasUnsavedChanges)
        }

    @Test
    fun `onDismissUnsavedChangesDialog hides the dialog`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.nameState = "Test"
            viewModel.onBackPressedWithUnsavedChanges()

            advanceUntilIdle()

            assertTrue(viewModel.showDismissUnsavedChangesDialog)

            viewModel.onDismissUnsavedChangesDialog()

            assertFalse(viewModel.showDismissUnsavedChangesDialog)
        }

    @Test
    fun `onDiscardChanges dismisses and calls callback`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.nameState = "Test"
            viewModel.onBackPressedWithUnsavedChanges()

            advanceUntilIdle()

            assertTrue(viewModel.showDismissUnsavedChangesDialog)

            var dismissed = false
            viewModel.onDiscardChanges { dismissed = true }

            assertFalse(viewModel.showDismissUnsavedChangesDialog)
            assertTrue(dismissed)
        }

    @Test
    fun `existing expense with default reminder shown when DB has no reminders matches default`() =
        runTest {
            val existingExpense =
                RecurringExpenseData(
                    id = 1,
                    name = "Netflix",
                    description = "Streaming",
                    price = CurrencyValue(9.99f, "USD"),
                    monthlyPrice = CurrencyValue(9.99f, "USD"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = null,
                    notifyForExpense = true,
                    reminders = emptyList(),
                )

            expenseRepository.insert(existingExpense)

            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = 1,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // Should show default reminder but no unsaved changes
            assertEquals(1, viewModel.reminders.size)
            assertEquals(3, viewModel.reminders[0].daysBeforePayment)

            // Should have no unsaved changes since the default reminder matches expectations
            assertFalse(viewModel.hasUnsavedChanges)
        }

    @Test
    fun `updateExpense fails when name is blank`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.nameState = ""
            viewModel.priceState = "10.00"

            var updateSuccessful: Boolean? = null
            viewModel.updateExpense { successful ->
                updateSuccessful = successful
            }

            advanceUntilIdle()

            assertFalse(updateSuccessful!!)
            assertTrue(viewModel.nameInputError.value)
        }

    @Test
    fun `updateExpense fails when price is invalid`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.nameState = "Netflix"
            viewModel.priceState = "invalid"

            var updateSuccessful: Boolean? = null
            viewModel.updateExpense { successful ->
                updateSuccessful = successful
            }

            advanceUntilIdle()

            assertFalse(updateSuccessful!!)
            assertTrue(viewModel.priceInputError.value)
        }

    @Test
    fun `updateExpense succeeds with valid input for new expense`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.nameState = "Netflix"
            viewModel.priceState = "12.99"

            var updateSuccessful: Boolean? = null
            viewModel.updateExpense { successful ->
                updateSuccessful = successful
            }

            advanceUntilIdle()

            assertTrue(updateSuccessful!!)
            assertFalse(viewModel.nameInputError.value)
            assertFalse(viewModel.priceInputError.value)

            // Verify the expense was saved
            val expenses = expenseRepository.allRecurringExpenses.first()
            assertEquals(1, expenses.size)
            assertEquals("Netflix", expenses[0].name)
        }

    @Test
    fun `updateExpense succeeds with valid input for existing expense`() =
        runTest {
            val existingExpense =
                RecurringExpenseData(
                    id = 1,
                    name = "Netflix",
                    description = "Streaming",
                    price = CurrencyValue(9.99f, "USD"),
                    monthlyPrice = CurrencyValue(9.99f, "USD"),
                    everyXRecurrence = 1,
                    recurrence = Recurrence.Monthly,
                    tags = emptyList(),
                    firstPayment = null,
                    notifyForExpense = true,
                    reminders = listOf(Reminder(id = 1, daysBeforePayment = 3)),
                )

            expenseRepository.insert(existingExpense)

            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = 1,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            viewModel.nameState = "Netflix Premium"
            viewModel.priceState = "15.99"

            var updateSuccessful: Boolean? = null
            viewModel.updateExpense { successful ->
                updateSuccessful = successful
            }

            advanceUntilIdle()

            assertTrue(updateSuccessful!!)

            // Verify the expense was updated
            val updatedExpense = expenseRepository.getRecurringExpenseById(1)
            assertEquals("Netflix Premium", updatedExpense?.name)
            assertEquals(15.99f, updatedExpense?.price?.value)
        }

    @Test
    fun `removing last reminder disables notifications`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            assertTrue(viewModel.notifyForExpense)
            assertEquals(1, viewModel.reminders.size)

            viewModel.removeReminder(viewModel.reminders[0].id)

            assertFalse(viewModel.notifyForExpense)
            assertEquals(0, viewModel.reminders.size)
        }

    @Test
    fun `removing a reminder keeps the others`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.addReminder(7)
            viewModel.addReminder(14)
            val (first, second, third) = viewModel.reminders.toList()
            assertEquals(3, setOf(first.id, second.id, third.id).size)

            viewModel.removeReminder(first.id)

            assertEquals(listOf(second, third), viewModel.reminders.toList())
        }

    @Test
    fun `reminders are saved sorted and without temporary ids`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.nameState = "Test"
            viewModel.priceState = "10"
            viewModel.addReminder(7)

            viewModel.addReminder(1)
            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()

            val saved =
                expenseRepository.allRecurringExpenses
                    .first()
                    .single()
                    .reminders
            assertEquals(listOf(1, 3, 7), saved.map { it.daysBeforePayment })
            assertTrue(saved.all { it.id == 0 })
        }

    @Test
    fun `duplicate reminders of older versions are saved once`() =
        runTest {
            val lastNotification = today.atStartOfDayIn(TimeZone.UTC)
            expenseRepository.insert(
                expenseToDuplicate.copy(reminders = listOf(Reminder(5, 2), Reminder(6, 2, lastNotification))),
            )
            val viewModel = createEditViewModel()
            advanceUntilIdle()

            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()
            assertEquals(listOf(Reminder(6, 2, lastNotification)), savedExpense().reminders)
        }

    @Test
    fun `interval has to be positive`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.nameState = "Test"
            viewModel.priceState = "10"

            listOf("0", "00", "-1", "abc").forEach { interval ->
                viewModel.everyXRecurrenceState = interval
                viewModel.updateExpense { assertFalse(it, interval) }
                advanceUntilIdle()
                assertTrue(viewModel.everyXRecurrenceInputError.value, interval)
            }
            assertEquals(emptyList(), expenseRepository.allRecurringExpenses.first())

            viewModel.everyXRecurrenceState = "2"
            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()
            assertFalse(viewModel.everyXRecurrenceInputError.value)
            assertEquals(
                2,
                expenseRepository.allRecurringExpenses
                    .first()
                    .single()
                    .everyXRecurrence,
            )
        }

    private suspend fun savedReminderDays() =
        expenseRepository.allRecurringExpenses
            .first()
            .single()
            .reminders
            .map { it.daysBeforePayment }

    private fun createNewExpenseViewModel() =
        EditRecurringExpenseViewModel(
            expenseId = null,
            expenseRepository = expenseRepository,
            currencyProvider = currencyProvider,
            userPreferencesRepository = userPreferencesRepository,
        )

    @Test
    fun `duplicating copies everything into a new expense`() =
        runTest {
            val original =
                expenseToDuplicate.copy(
                    endDate = today.atStartOfDayIn(TimeZone.UTC),
                    archivedDate = today.atStartOfDayIn(TimeZone.UTC),
                )
            expenseRepository.insert(original)
            val viewModel = createDuplicateViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.isNewExpense)
            assertTrue(viewModel.hasUnsavedChanges)
            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()

            // New expenses are saved with the id 0, so that the database creates one.
            val duplicate = expenseRepository.getRecurringExpenseById(0)!!
            assertEquals(listOf(Reminder(id = 0, daysBeforePayment = 2)), duplicate.reminders)
            assertEquals(
                original.copy(id = 0, archivedDate = null, reminders = duplicate.reminders),
                duplicate,
            )
            assertEquals(original, expenseRepository.getRecurringExpenseById(1))
        }

    @Test
    fun `duplicating drops an end date that is over`() =
        runTest {
            expenseRepository.insert(
                expenseToDuplicate.copy(endDate = today.minus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)),
            )
            val viewModel = createDuplicateViewModel()
            advanceUntilIdle()

            assertEquals(null, viewModel.endDate)
        }

    @Test
    fun `turning on the confirmation asks about payments before today`() =
        runTest {
            // Paid on January 10 and February 10, and due today, which is not asked about.
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 10)))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            viewModel.requireManualConfirmation = true

            viewModel.updateExpense { fail("Has to ask first") }
            advanceUntilIdle()
            assertEquals(2, viewModel.openEarlierPayments.size)
            assertFalse(savedExpense().requireManualConfirmation)

            assertNull(viewModel.savedExpenseId)
            viewModel.saveWithEarlierPayments(arePaid = true)
            advanceUntilIdle()
            assertEquals(1, viewModel.savedExpenseId)
            assertTrue(savedExpense().requireManualConfirmation)
            assertEquals(
                setOf(LocalDate(2026, 1, 10), LocalDate(2026, 2, 10)).map { it.epoch() }.toSet(),
                expenseRepository.getPaymentRecordsForExpense(1).toSet(),
            )
        }

    @Test
    fun `saves the expense that the question was asked for`() =
        runTest {
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 10)))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            viewModel.requireManualConfirmation = true
            viewModel.updateExpense {}
            advanceUntilIdle()
            // The payments of the question don't fit to this interval.
            viewModel.everyXRecurrenceState = "2"

            viewModel.saveWithEarlierPayments(arePaid = true)
            advanceUntilIdle()
            assertEquals(1, savedExpense().everyXRecurrence)
            assertEquals(2, expenseRepository.getPaymentRecordsForExpense(1).size)
        }

    @Test
    fun `does not ask about payments after an archive date that was restored while editing`() =
        runTest {
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 10)))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            expenseRepository.archive(1, LocalDate(2026, 1, 20).epoch())
            viewModel.requireManualConfirmation = true

            viewModel.updateExpense { fail("Has to ask first") }
            advanceUntilIdle()
            assertEquals(listOf(LocalDate(2026, 1, 10).epoch()), viewModel.openEarlierPayments)
        }

    @Test
    fun `earlier payments can be left open`() =
        runTest {
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 10)))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            viewModel.requireManualConfirmation = true
            viewModel.updateExpense {}
            advanceUntilIdle()

            viewModel.saveWithEarlierPayments(arePaid = false)
            advanceUntilIdle()
            assertTrue(savedExpense().requireManualConfirmation)
            assertTrue(expenseRepository.getPaymentRecordsForExpense(1).isEmpty())
        }

    @Test
    fun `dismissing the question saves nothing and it uses the date selected last`() =
        runTest {
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 10)))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            viewModel.requireManualConfirmation = true
            viewModel.updateExpense {}
            advanceUntilIdle()
            viewModel.onDismissEarlierPaymentsDialog()
            advanceUntilIdle()
            assertTrue(viewModel.openEarlierPayments.isEmpty())
            assertFalse(savedExpense().requireManualConfirmation)

            viewModel.firstPaymentDate = today.atStartOfDayIn(TimeZone.UTC)
            var isSaved = false
            viewModel.updateExpense { isSaved = it }
            advanceUntilIdle()
            assertTrue(isSaved)
            assertTrue(savedExpense().requireManualConfirmation)
        }

    @Test
    fun `does not ask again if the confirmation was already required`() =
        runTest {
            expenseRepository.insert(
                monthlySince(LocalDate(2026, 1, 10)).copy(requireManualConfirmation = true),
            )
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            viewModel.nameState = "Changed"
            var isSaved = false
            viewModel.updateExpense { isSaved = it }
            advanceUntilIdle()

            assertTrue(isSaved)
            assertEquals("Changed", savedExpense().name)
        }

    @Test
    fun `new expenses with earlier payments ask as well and are saved only once`() =
        runTest {
            expenseRepository.insert(
                monthlySince(LocalDate(2026, 2, 10)).copy(requireManualConfirmation = true),
            )
            val viewModel = createDuplicateViewModel()
            advanceUntilIdle()
            viewModel.updateExpense { fail("Has to ask first") }
            advanceUntilIdle()
            assertEquals(1, viewModel.openEarlierPayments.size)

            val insertCount = expenseRepository.insertCount
            repeat(2) { viewModel.saveWithEarlierPayments(arePaid = true) }
            advanceUntilIdle()
            assertEquals(insertCount + 1, expenseRepository.insertCount)
            assertEquals(0, viewModel.savedExpenseId)
            assertEquals(
                listOf(LocalDate(2026, 2, 10).epoch()),
                expenseRepository.getPaymentRecordsForExpense(0),
            )
        }

    @Test
    fun `presets match the interval of the expense`() =
        runTest {
            listOf(
                Triple(1, Recurrence.Weekly, RecurrencePreset.Weekly),
                Triple(1, Recurrence.Monthly, RecurrencePreset.Monthly),
                Triple(3, Recurrence.Monthly, RecurrencePreset.Quarterly),
                Triple(1, Recurrence.Yearly, RecurrencePreset.Yearly),
                Triple(1, Recurrence.Daily, RecurrencePreset.Custom),
                Triple(3, Recurrence.Weekly, RecurrencePreset.Custom),
            ).forEach { (every, recurrence, preset) ->
                expenseRepository = FakeExpenseRepository()
                expenseRepository.insert(
                    expenseToDuplicate.copy(everyXRecurrence = every, recurrence = recurrence),
                )
                val viewModel = createEditViewModel()
                advanceUntilIdle()

                assertEquals(preset, viewModel.recurrencePreset)
                assertFalse(viewModel.hasUnsavedChanges)
            }
        }

    @Test
    fun `selecting a preset sets the interval and going back is no change`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            assertEquals(RecurrencePreset.Monthly, viewModel.recurrencePreset)

            viewModel.onSelectRecurrencePreset(RecurrencePreset.Quarterly)
            Snapshot.sendApplyNotifications()
            advanceUntilIdle()
            assertEquals(RecurrencePreset.Quarterly, viewModel.recurrencePreset)
            assertEquals("3", viewModel.everyXRecurrenceState)
            assertEquals(Recurrence.Monthly, viewModel.selectedRecurrence)
            assertTrue(viewModel.hasUnsavedChanges)

            viewModel.onSelectRecurrencePreset(RecurrencePreset.Monthly)
            Snapshot.sendApplyNotifications()
            advanceUntilIdle()
            assertFalse(viewModel.hasUnsavedChanges)
        }

    @Test
    fun `custom stays selected while its values match a preset`() =
        runTest {
            expenseRepository.insert(expenseToDuplicate.copy(everyXRecurrence = 6))
            val viewModel = createEditViewModel()
            advanceUntilIdle()

            // Typing 12 passes 1, which is the monthly preset.
            viewModel.everyXRecurrenceState = "1"
            assertEquals(RecurrencePreset.Custom, viewModel.recurrencePreset)

            viewModel.onSelectRecurrencePreset(RecurrencePreset.Monthly)
            assertEquals(RecurrencePreset.Monthly, viewModel.recurrencePreset)
            viewModel.onSelectRecurrencePreset(RecurrencePreset.Custom)
            assertEquals(RecurrencePreset.Custom, viewModel.recurrencePreset)
        }

    @Test
    fun `preview follows the input`() =
        runTest {
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 15)))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            assertEquals(LocalDate(2026, 3, 15), viewModel.preview?.nextPayment)
            assertEquals(CurrencyValue(10f, "USD"), viewModel.preview?.monthlyPrice)
            assertEquals(CurrencyValue(120f, "USD"), viewModel.preview?.yearlyPrice)

            viewModel.priceState = "30"
            viewModel.onSelectRecurrencePreset(RecurrencePreset.Quarterly)
            assertEquals(LocalDate(2026, 4, 15), viewModel.preview?.nextPayment)
            assertEquals(10f, viewModel.preview!!.monthlyPrice.value, absoluteTolerance = 0.001f)

            viewModel.firstPaymentDate = null
            assertEquals(null, viewModel.preview?.nextPayment)
            assertEquals(120f, viewModel.preview!!.yearlyPrice.value, absoluteTolerance = 0.001f)
        }

    @Test
    fun `there is no preview for invalid input`() =
        runTest {
            expenseRepository.insert(expenseToDuplicate)
            val viewModel = createEditViewModel()
            advanceUntilIdle()

            viewModel.everyXRecurrenceState = "0"
            assertEquals(null, viewModel.preview)
            viewModel.everyXRecurrenceState = ""
            assertEquals(10f, viewModel.preview?.monthlyPrice?.value)
            viewModel.priceState = ""
            assertEquals(null, viewModel.preview)
        }

    @Test
    fun `next payment of the preview skips paid payments`() =
        runTest {
            expenseRepository.insert(
                monthlySince(LocalDate(2026, 1, 15)).copy(requireManualConfirmation = true),
                listOf(LocalDate(2026, 3, 15).epoch()),
            )
            val viewModel = createEditViewModel()
            advanceUntilIdle()

            assertEquals(LocalDate(2026, 4, 15), viewModel.preview?.nextPayment)
        }

    @Test
    fun `preview follows payments and archiving from a sync`() =
        runTest {
            expenseRepository.insert(monthlySince(LocalDate(2026, 3, 15)).copy(requireManualConfirmation = true))
            val viewModel = createEditViewModel()
            advanceUntilIdle()
            assertEquals(LocalDate(2026, 3, 15), viewModel.preview?.nextPayment)

            expenseRepository.markAsPaid(1, LocalDate(2026, 3, 15).epoch())
            advanceUntilIdle()
            assertEquals(LocalDate(2026, 4, 15), viewModel.preview?.nextPayment)

            expenseRepository.archive(1, today.epoch())
            advanceUntilIdle()
            assertEquals(null, viewModel.preview?.nextPayment)
        }

    @Test
    fun `preview is updated when a new day starts`() =
        runTest {
            var currentDate = LocalDate(2026, 3, 14)
            expenseRepository.insert(monthlySince(LocalDate(2026, 1, 15)))
            val viewModel = createEditViewModel(getToday = { currentDate })
            advanceUntilIdle()
            viewModel.priceState = "12"
            backgroundScope.launch { viewModel.keepPreviewUpToDate() }
            runCurrent()
            assertEquals(LocalDate(2026, 3, 15), viewModel.preview?.nextPayment)
            assertEquals(LocalDate(2026, 3, 15), viewModel.priceChangeInput?.startDate)

            currentDate = LocalDate(2026, 3, 15)
            advanceTimeBy(2.minutes)
            assertEquals(LocalDate(2026, 4, 15), viewModel.preview?.nextPayment)
            assertEquals(LocalDate(2026, 4, 15), viewModel.priceChangeInput?.startDate)
        }

    @Test
    fun `the monthly price is split between several tags`() =
        runTest {
            val tags = List(3) { Tag("Tag $it", 0xFF22D3EE, id = it + 1) }
            tags.forEach { expenseRepository.insert(it) }
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.priceState = "12"

            viewModel.onTagClick(tags[0])
            assertFalse(viewModel.hasSeveralTags)
            assertNull(viewModel.monthlyPricePerTag)

            viewModel.onTagClick(tags[1])
            assertTrue(viewModel.hasSeveralTags)
            assertEquals(6f, viewModel.monthlyPricePerTag?.value)
            assertEquals(viewModel.selectedCurrencyOption.currencyCode, viewModel.monthlyPricePerTag?.currencyCode)

            viewModel.onTagClick(tags[2])
            assertEquals(4f, viewModel.monthlyPricePerTag?.value)
            viewModel.onSelectRecurrencePreset(RecurrencePreset.Yearly)
            assertEquals(1f / 3, viewModel.monthlyPricePerTag?.value ?: 0f, 0.0001f)
        }

    @Test
    fun `there is nothing to split without a price`() =
        runTest {
            val tags = List(2) { Tag("Tag $it", 0xFF22D3EE, id = it + 1) }
            tags.forEach { expenseRepository.insert(it) }
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            tags.forEach(viewModel::onTagClick)

            listOf("", "abc", "0").forEach {
                viewModel.priceState = it
                assertTrue(viewModel.hasSeveralTags)
                assertNull(viewModel.monthlyPricePerTag)
            }
            viewModel.priceState = "-10"
            assertEquals(-5f, viewModel.monthlyPricePerTag?.value)
        }

    @Test
    fun `preview of an archived expense has no next payment`() =
        runTest {
            expenseRepository.insert(
                monthlySince(LocalDate(2026, 1, 15)).copy(archivedDate = today.atStartOfDayIn(TimeZone.UTC)),
            )
            val viewModel = createEditViewModel()
            advanceUntilIdle()

            assertEquals(null, viewModel.preview?.nextPayment)
            assertEquals(10f, viewModel.preview?.monthlyPrice?.value)
        }

    @Test
    fun `errors appear after trying to save and disappear with valid input`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            assertFalse(viewModel.priceInputError.value)

            viewModel.updateExpense { assertFalse(it) }
            advanceUntilIdle()
            assertTrue(viewModel.priceInputError.value)
            assertTrue(viewModel.nameInputError.value)

            viewModel.priceState = "5"
            assertFalse(viewModel.priceInputError.value)
            assertTrue(viewModel.nameInputError.value)
        }

    private suspend fun savedExpense() = expenseRepository.getRecurringExpenseById(1)!!

    private fun LocalDate.epoch() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

    private fun monthlySince(firstPayment: LocalDate) =
        expenseToDuplicate.copy(firstPayment = firstPayment.atStartOfDayIn(TimeZone.UTC))

    private fun createEditViewModel(getToday: () -> LocalDate = { today }) =
        EditRecurringExpenseViewModel(
            expenseId = 1,
            expenseRepository = expenseRepository,
            currencyProvider = currencyProvider,
            userPreferencesRepository = userPreferencesRepository,
            now = { getToday().atTime(12, 0).toInstant(TimeZone.currentSystemDefault()) },
        )

    private val expenseToDuplicate =
        RecurringExpenseData(
            id = 1,
            name = "Gym",
            description = "Gold",
            price = CurrencyValue(10f, "USD"),
            monthlyPrice = CurrencyValue(10f, "USD"),
            everyXRecurrence = 1,
            recurrence = Recurrence.Monthly,
            tags = emptyList(),
            firstPayment = LocalDate(2026, 1, 1).atStartOfDayIn(TimeZone.UTC),
            notifyForExpense = true,
            reminders = listOf(Reminder(5, 2, today.atStartOfDayIn(TimeZone.UTC))),
        )

    private fun createDuplicateViewModel() =
        EditRecurringExpenseViewModel(
            expenseId = null,
            expenseRepository = expenseRepository,
            currencyProvider = currencyProvider,
            userPreferencesRepository = userPreferencesRepository,
            duplicateFromId = 1,
            now = { today.atTime(12, 0).toInstant(TimeZone.currentSystemDefault()) },
        )
}
