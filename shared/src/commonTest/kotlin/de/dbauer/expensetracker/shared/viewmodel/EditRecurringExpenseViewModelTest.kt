package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.snapshots.Snapshot
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurrencePreset
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.model.FakeCurrencyProvider
import de.dbauer.expensetracker.shared.model.database.FakeExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
        expenseRepository = FakeExpenseRepository()
        userPreferencesRepository = FakeUserPreferencesRepository()
        currencyProvider = FakeCurrencyProvider()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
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
    fun `updateReminder updates existing reminder by id`() =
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

            // Update the first reminder (which should be 3 days after sorting)
            viewModel.updateReminder(viewModel.reminders[0].id, "5")

            val reminders = viewModel.reminders
            assertEquals(5, reminders[0].daysBeforePayment)
            assertEquals(3, reminders.size)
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
    fun `isNewReminderDuplicate returns true for existing days`() =
        runTest {
            val viewModel =
                EditRecurringExpenseViewModel(
                    expenseId = null,
                    expenseRepository = expenseRepository,
                    currencyProvider = currencyProvider,
                    userPreferencesRepository = userPreferencesRepository,
                )

            advanceUntilIdle()

            // Default reminder is 3 days
            assertTrue(viewModel.isNewReminderDuplicate(3))
            assertFalse(viewModel.isNewReminderDuplicate(7))

            viewModel.addReminder(7)

            assertTrue(viewModel.isNewReminderDuplicate(7))
            assertFalse(viewModel.isNewReminderDuplicate(14))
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
    fun `removing a reminder keeps the ids of the others and ignores late edits`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.addReminder(7)
            viewModel.addReminder(14)
            val (first, second, third) = viewModel.reminders.toList()
            assertEquals(3, setOf(first.id, second.id, third.id).size)

            viewModel.removeReminder(first.id)
            viewModel.updateReminder(first.id, "20")

            assertEquals(listOf(second, third), viewModel.reminders.toList())
        }

    @Test
    fun `saving directly after an edit stores the new value and no temporary ids`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.nameState = "Test"
            viewModel.priceState = "10"
            viewModel.addReminder(7)

            viewModel.updateReminder(viewModel.reminders[1].id, "9")
            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()

            val saved =
                expenseRepository.allRecurringExpenses
                    .first()
                    .single()
                    .reminders
            assertEquals(listOf(3, 9), saved.map { it.daysBeforePayment })
            assertTrue(saved.all { it.id == 0 })
        }

    @Test
    fun `duplicate reminders block saving until the conflict is gone`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.nameState = "Test"
            viewModel.priceState = "10"
            viewModel.addReminder(7)
            viewModel.addReminder(14)
            val (_, second, third) = viewModel.reminders.toList()

            viewModel.updateReminder(third.id, "7")
            assertTrue(viewModel.isReminderInvalid(third.id))
            viewModel.updateExpense { assertFalse(it) }
            advanceUntilIdle()
            assertTrue(expenseRepository.allRecurringExpenses.first().isEmpty())

            viewModel.removeReminder(second.id)
            assertFalse(viewModel.isReminderInvalid(third.id))
            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()
            assertEquals(listOf(3, 7), savedReminderDays())
        }

    @Test
    fun `empty reminder blocks saving and is only marked after trying to save`() =
        runTest {
            val viewModel = createNewExpenseViewModel()
            advanceUntilIdle()
            viewModel.nameState = "Test"
            viewModel.priceState = "10"
            val id = viewModel.reminders.single().id

            viewModel.updateReminder(id, "")
            assertFalse(viewModel.isReminderInvalid(id))
            viewModel.updateExpense { assertFalse(it) }
            advanceUntilIdle()
            assertTrue(viewModel.isReminderInvalid(id))
            assertTrue(expenseRepository.allRecurringExpenses.first().isEmpty())

            viewModel.updateReminder(id, "5")
            assertFalse(viewModel.isReminderInvalid(id))
            viewModel.updateExpense { assertTrue(it) }
            advanceUntilIdle()
            assertEquals(listOf(5), savedReminderDays())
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

            var isSaved = false
            viewModel.saveWithEarlierPayments(arePaid = true) { isSaved = true }
            advanceUntilIdle()
            assertTrue(isSaved)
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

            viewModel.saveWithEarlierPayments(arePaid = true) {}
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

            viewModel.saveWithEarlierPayments(arePaid = false) {}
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

            var savedCount = 0
            repeat(2) { viewModel.saveWithEarlierPayments(arePaid = true) { savedCount++ } }
            advanceUntilIdle()
            assertEquals(1, savedCount)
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
            backgroundScope.launch { viewModel.keepPreviewUpToDate() }
            runCurrent()
            assertEquals(LocalDate(2026, 3, 15), viewModel.preview?.nextPayment)

            currentDate = LocalDate(2026, 3, 15)
            advanceTimeBy(2.minutes)
            assertEquals(LocalDate(2026, 4, 15), viewModel.preview?.nextPayment)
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
