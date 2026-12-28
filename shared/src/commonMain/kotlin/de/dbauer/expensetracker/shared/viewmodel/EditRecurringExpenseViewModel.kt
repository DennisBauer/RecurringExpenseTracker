package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyOption
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurrencePreset
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.ReminderInput
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.data.getMonthlyPrice
import de.dbauer.expensetracker.shared.model.CurrencyProvider
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import de.dbauer.expensetracker.shared.model.ExpensePaymentCalculator
import de.dbauer.expensetracker.shared.model.currentDateFlow
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import de.dbauer.expensetracker.shared.toFloatLocaleAware
import de.dbauer.expensetracker.shared.toLocalString
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

/** @property nextPayment null without a first payment date or if there are no more payments */
data class ExpensePreview(
    val nextPayment: LocalDate?,
    val monthlyPrice: CurrencyValue,
    val yearlyPrice: CurrencyValue,
)

class EditRecurringExpenseViewModel(
    private val expenseId: Int?,
    private val expenseRepository: IExpenseRepository,
    private val currencyProvider: CurrencyProvider,
    userPreferencesRepository: IUserPreferencesRepository,
    private val duplicateFromId: Int? = null,
    private val now: () -> Instant = { Clock.System.now() },
) : ViewModel() {
    var nameState by mutableStateOf("")
    val nameInputError = mutableStateOf(false)
    var descriptionState by mutableStateOf("")
    var priceState by mutableStateOf("")
    var selectedCurrencyOption by mutableStateOf(CurrencyOption("", ""))
    var availableCurrencyOptions = mutableStateListOf<CurrencyOption>()
    val priceInputError = mutableStateOf(false)
    var everyXRecurrenceState by mutableStateOf("")
    val everyXRecurrenceInputError = mutableStateOf(false)
    var currencyError by mutableStateOf(false)
        private set
    var selectedRecurrence by mutableStateOf(Recurrence.Monthly)

    /** Keeps the custom input open while its values match another preset. */
    private var isCustomRecurrence by mutableStateOf(false)
    val recurrencePreset: RecurrencePreset
        get() =
            RecurrencePreset.entries.firstOrNull {
                !isCustomRecurrence && it.everyXRecurrence == interval && it.recurrence == selectedRecurrence
            } ?: RecurrencePreset.Custom

    /** An empty input counts as 1. Null if the input is invalid. */
    private val interval: Int?
        get() = if (everyXRecurrenceState.isBlank()) 1 else everyXRecurrenceState.toIntOrNull()?.takeIf { it > 0 }

    var firstPaymentDate: Instant? by mutableStateOf(null)
    var endDate: Instant? by mutableStateOf(null)
    private var archivedDate: Instant? by mutableStateOf(null)
    private var paidDates by mutableStateOf<Set<Long>>(emptySet())
    private var today by mutableStateOf(DateTimeCalculator.getCurrentLocalDate(now()))

    /** What the current input means. Null as long as the price or the recurrence is invalid. */
    val preview: ExpensePreview? by derivedStateOf { createPreview() }

    private var _tags = mutableStateMapOf<Tag, Boolean>()
    val tags: List<Pair<Tag, Boolean>>
        get() =
            _tags.toList().sortedWith(
                compareByDescending<Pair<Tag, Boolean>> { it.second }.thenBy { it.first.title },
            )

    var expenseNotificationEnabledGlobally = userPreferencesRepository.upcomingPaymentNotification
    var notifyForExpense by mutableStateOf(true)

    var reminders = mutableStateListOf<ReminderInput>()
        private set

    var requireManualConfirmation by mutableStateOf(false)

    private var nextNewReminderId = -1
    private var emptyReminderError by mutableStateOf(false)

    // Store the last reminder configuration before disabling
    private var lastRemindersBeforeDisabling = mutableListOf<ReminderInput>()

    /** Asks whether these payments were already paid if it isn't empty. */
    var openEarlierPayments by mutableStateOf<List<Long>>(emptyList())
        private set

    /** The expense that [openEarlierPayments] were calculated for. */
    private var expenseWithOpenPayments: RecurringExpenseData? = null

    /** Stays true after saving, so that nothing is saved twice while the screen closes. */
    private var isSaving = false

    var showDismissUnsavedChangesDialog by mutableStateOf(false)

    var hasUnsavedChanges by mutableStateOf(false)
        private set

    val isNewExpense = expenseId == null

    private val defaultCurrency = userPreferencesRepository.defaultCurrency.get()
    private var defaultReminderDays by mutableIntStateOf(0)

    init {
        viewModelScope.launch {
            val availableCurrencies =
                currencyProvider.retrieveCurrencies().map {
                    CurrencyOption(it.code, "${it.name} (${it.symbol})")
                }
            availableCurrencyOptions.addAll(availableCurrencies)

            defaultReminderDays = userPreferencesRepository.upcomingPaymentNotificationDaysAdvance.get().first()

            val expenseToLoad = expenseId ?: duplicateFromId
            if (expenseToLoad != null) {
                expenseRepository
                    .getRecurringExpenseById(expenseToLoad)
                    ?.let { if (isNewExpense) it.toDuplicate() else it }
                    ?.let { expense ->
                        nameState = expense.name
                        descriptionState = expense.description
                        priceState = expense.price.value.toLocalString()
                        everyXRecurrenceState = expense.everyXRecurrence.toString()
                        selectedRecurrence = expense.recurrence
                        isCustomRecurrence = recurrencePreset == RecurrencePreset.Custom
                        firstPaymentDate = expense.firstPayment
                        endDate = expense.endDate
                        expense.tags.forEach {
                            _tags[it] = true
                        }
                        notifyForExpense = expense.notifyForExpense
                        requireManualConfirmation = expense.requireManualConfirmation
                        reminders.clear()

                        // If no custom reminders exist but notifications are enabled, show global default
                        if (expense.reminders.isEmpty() && expense.notifyForExpense) {
                            reminders.add(createNewReminder(defaultReminderDays))
                        } else {
                            // Sort reminders initially when loading from database
                            reminders.addAll(
                                expense.reminders.sortedBy { it.daysBeforePayment }.map {
                                    if (isNewExpense) {
                                        createNewReminder(it.daysBeforePayment)
                                    } else {
                                        ReminderInput(
                                            it.id,
                                            it.daysBeforePayment.toString(),
                                            it.lastNotificationDate,
                                        )
                                    }
                                },
                            )
                        }

                        availableCurrencies.firstOrNull { it.currencyCode == expense.price.currencyCode }?.let {
                            selectedCurrencyOption = it
                        }
                    }
            } else {
                availableCurrencies.firstOrNull { it.currencyCode == getDefaultCurrencyCode() }?.let {
                    selectedCurrencyOption = it
                }
                if (notifyForExpense) {
                    reminders.add(createNewReminder(defaultReminderDays))
                }
            }

            snapshotFlow {
                listOf(
                    nameState,
                    descriptionState,
                    priceState,
                    selectedCurrencyOption,
                    everyXRecurrenceState,
                    selectedRecurrence,
                    firstPaymentDate,
                    endDate,
                    notifyForExpense,
                    requireManualConfirmation,
                    _tags.toMap(),
                    reminders.toList(),
                )
            }.collect {
                hasUnsavedChanges = checkHasUnsavedChanges()
            }
        }
        if (expenseId != null) {
            // A sync can change both while the screen is open.
            viewModelScope.launch {
                expenseRepository.paymentRecords.collect { paidDates = it[expenseId].orEmpty() }
            }
            viewModelScope.launch {
                expenseRepository.observeRecurringExpense(expenseId).collect { archivedDate = it?.archivedDate }
            }
        }
        viewModelScope.launch {
            expenseRepository.allTags.collect { newTags ->
                newTags.forEach { tag ->
                    if (tag !in _tags) {
                        _tags[tag] = _tags.entries.firstOrNull { it.key.id == tag.id }?.value ?: false
                    }
                }
                val tagsToRemove = _tags.keys.filter { it !in newTags }
                tagsToRemove.forEach {
                    _tags.remove(it)
                }
            }
        }
    }

    /** Updates [preview] when a new day starts. Never returns, so the screen calls it while it is visible. */
    suspend fun keepPreviewUpToDate() {
        currentDateFlow(now).collect { today = it }
    }

    fun onSelectRecurrencePreset(preset: RecurrencePreset) {
        isCustomRecurrence = preset == RecurrencePreset.Custom
        preset.everyXRecurrence?.let { everyXRecurrenceState = it.toString() }
        preset.recurrence?.let { selectedRecurrence = it }
    }

    fun onTagClick(tag: Tag) {
        val existingState = _tags[tag] ?: false
        _tags[tag] = !existingState
    }

    fun onNotifyForExpenseChange(enabled: Boolean) {
        notifyForExpense = enabled

        if (enabled) {
            // If we have stored reminders from before disabling, restore them
            if (lastRemindersBeforeDisabling.isNotEmpty()) {
                reminders.clear()
                reminders.addAll(lastRemindersBeforeDisabling)
                lastRemindersBeforeDisabling.clear()
            } else if (reminders.isEmpty()) {
                // Otherwise add a default reminder if none exist
                reminders.add(createNewReminder(defaultReminderDays))
            }
        } else {
            if (reminders.isNotEmpty()) {
                lastRemindersBeforeDisabling.clear()
                lastRemindersBeforeDisabling.addAll(reminders)
            }
            reminders.clear()
        }
    }

    fun addReminder(daysBeforePayment: Int) {
        // Prevent adding duplicate reminders with the same days before payment
        if (reminders.none { it.daysBeforePayment == daysBeforePayment }) {
            reminders.add(createNewReminder(daysBeforePayment))
        }
    }

    fun updateReminder(
        id: Int,
        daysInput: String,
    ) {
        val index = reminders.indexOfFirst { it.id == id }
        if (index != -1) {
            reminders[index] = reminders[index].copy(daysInput = daysInput)
        }
    }

    fun removeReminder(id: Int) {
        val index = reminders.indexOfFirst { it.id == id }
        if (index == -1) return

        reminders.removeAt(index)
        if (reminders.isEmpty()) {
            notifyForExpense = false
        }
    }

    /** Duplicates are invalid right away, empty reminders only after trying to save. */
    fun isReminderInvalid(id: Int): Boolean {
        val days = reminders.firstOrNull { it.id == id }?.daysBeforePayment ?: return emptyReminderError
        return reminders.any { it.id != id && it.daysBeforePayment == days }
    }

    fun isNewReminderDuplicate(daysBeforePayment: Int): Boolean {
        return reminders.any { it.daysBeforePayment == daysBeforePayment }
    }

    /**
     * Calls [response] when the expense is saved or the input is invalid. If [openEarlierPayments] has
     * to be answered first, it isn't called and [saveWithEarlierPayments] continues.
     */
    fun updateExpense(response: (successful: Boolean) -> Unit) {
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            if (!verifyUserInput()) {
                isSaving = false
                response(false)
                return@launch
            }
            val recurringExpense = createRecurringExpenseData()
            val openPayments = findOpenEarlierPayments(recurringExpense)
            if (openPayments.isEmpty()) {
                save(recurringExpense, emptyList())
                response(true)
            } else {
                expenseWithOpenPayments = recurringExpense
                openEarlierPayments = openPayments
                isSaving = false
            }
        }
    }

    fun saveWithEarlierPayments(
        arePaid: Boolean,
        onSaved: () -> Unit,
    ) {
        val recurringExpense = expenseWithOpenPayments
        if (isSaving || recurringExpense == null) return
        isSaving = true
        val paidPaymentDates = if (arePaid) openEarlierPayments else emptyList()
        openEarlierPayments = emptyList()
        viewModelScope.launch {
            save(recurringExpense, paidPaymentDates)
            onSaved()
        }
    }

    fun onDismissEarlierPaymentsDialog() {
        expenseWithOpenPayments = null
        openEarlierPayments = emptyList()
    }

    /** The payments before today that nobody could confirm yet, because the confirmation was just turned on. */
    private suspend fun findOpenEarlierPayments(expense: RecurringExpenseData): List<Long> {
        if (!expense.requireManualConfirmation) return emptyList()
        val savedExpense = expenseId?.let { expenseRepository.getRecurringExpenseById(it) }
        if (savedExpense?.requireManualConfirmation == true) return emptyList()

        val paidDates =
            expenseId?.let { expenseRepository.getPaymentRecordsForExpense(it) }.orEmpty().toSet()
        val today = DateTimeCalculator.getCurrentLocalDate(now())
        return ExpensePaymentCalculator
            // The archive date can change while editing, for example with "Undo", and saving keeps it.
            .calculate(expense.copy(archivedDate = (savedExpense ?: expense).archivedDate), paidDates, today)
            ?.payments
            .orEmpty()
            .filter { !it.isPaid && it.date < today }
            .map { it.dateEpoch }
    }

    private suspend fun save(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long>,
    ) {
        if (expenseId == null) {
            expenseRepository.insert(recurringExpense, paidPaymentDates)
        } else {
            expenseRepository.update(recurringExpense, paidPaymentDates)
        }
    }

    fun onBackPressedWithUnsavedChanges() {
        showDismissUnsavedChangesDialog = true
    }

    fun onDismissUnsavedChangesDialog() {
        showDismissUnsavedChangesDialog = false
    }

    fun onDiscardChanges(onDismiss: () -> Unit) {
        showDismissUnsavedChangesDialog = false
        onDismiss()
    }

    private fun RecurringExpenseData.toDuplicate(): RecurringExpenseData =
        copy(
            archivedDate = null,
            // With an end date that is over, the new expense would be archived right away.
            endDate = endDate?.takeIf { it >= DateTimeCalculator.getEndDateCutoff(now()) },
        )

    /** Unsaved reminders get a unique negative ID, which is replaced by 0 (auto-generate) when saving. */
    private fun createNewReminder(daysBeforePayment: Int): ReminderInput {
        return ReminderInput(id = nextNewReminderId--, daysInput = daysBeforePayment.toString())
    }

    private fun createPreview(): ExpensePreview? {
        if (!isPriceValid(priceState) || interval == null) return null
        // The currency isn't loaded yet.
        if (selectedCurrencyOption.currencyCode.isBlank()) return null
        val expense = createRecurringExpenseData()
        return ExpensePreview(
            nextPayment = ExpensePaymentCalculator.calculate(expense, paidDates, today)?.nextPayment?.date,
            monthlyPrice = expense.monthlyPrice,
            yearlyPrice = expense.monthlyPrice.copy(value = expense.monthlyPrice.value * 12),
        )
    }

    private fun createRecurringExpenseData(): RecurringExpenseData {
        val price = priceState.toFloatLocaleAware() ?: 0f
        val everyXRecurrence = interval ?: 1
        return RecurringExpenseData(
            id = expenseId ?: 0,
            name = nameState,
            description = descriptionState,
            price = CurrencyValue(price, selectedCurrencyOption.currencyCode),
            monthlyPrice =
                CurrencyValue(
                    selectedRecurrence.getMonthlyPrice(price, everyXRecurrence),
                    selectedCurrencyOption.currencyCode,
                ),
            everyXRecurrence = everyXRecurrence,
            recurrence = selectedRecurrence,
            tags = tags.filter { it.second }.map { it.first },
            firstPayment = firstPaymentDate,
            notifyForExpense = notifyForExpense,
            reminders =
                reminders
                    .mapNotNull { reminder ->
                        reminder.daysBeforePayment?.let { days ->
                            Reminder(reminder.id.coerceAtLeast(0), days, reminder.lastNotificationDate)
                        }
                    }.sortedBy { it.daysBeforePayment },
            requireManualConfirmation = requireManualConfirmation,
            endDate = endDate,
            archivedDate = archivedDate,
        )
    }

    private fun verifyUserInput(): Boolean {
        nameInputError.value = false
        priceInputError.value = false
        everyXRecurrenceInputError.value = false
        currencyError = false
        emptyReminderError = false

        var everythingCorrect = true
        if (!isNameValid(nameState)) {
            nameInputError.value = true
            everythingCorrect = false
        }
        if (!isPriceValid(priceState)) {
            priceInputError.value = true
            everythingCorrect = false
        }
        if (interval == null) {
            everyXRecurrenceInputError.value = true
            everythingCorrect = false
        }
        if (!currencyIsValid(selectedCurrencyOption.currencyName)) {
            currencyError = true
            everythingCorrect = false
        }
        if (reminders.any { it.daysBeforePayment == null }) {
            emptyReminderError = true
            everythingCorrect = false
        }
        if (reminders.any { isReminderInvalid(it.id) }) {
            everythingCorrect = false
        }
        return everythingCorrect
    }

    private fun isNameValid(name: String): Boolean {
        return name.isNotBlank()
    }

    private fun isPriceValid(price: String): Boolean {
        return price.toFloatLocaleAware() != null
    }

    private fun currencyIsValid(currency: String): Boolean {
        val currencyOption = CurrencyOption(selectedCurrencyOption.currencyCode, currency)
        return currency.isNotBlank() && availableCurrencyOptions.any { it == currencyOption }
    }

    private suspend fun getDefaultCurrencyCode(): String {
        return defaultCurrency.first().ifBlank { getSystemCurrencyCode() }
    }

    /**
     * Check if there are unsaved changes compared to the database values
     */
    private suspend fun checkHasUnsavedChanges(): Boolean {
        if (expenseId == null) {
            // For new expenses, check if any field has been filled in
            return nameState.isNotBlank() ||
                descriptionState.isNotBlank() ||
                priceState.isNotBlank() ||
                interval != 1 ||
                selectedRecurrence != Recurrence.Monthly ||
                firstPaymentDate != null ||
                endDate != null ||
                tags.any { it.second } ||
                !notifyForExpense ||
                requireManualConfirmation ||
                reminders.size != 1 ||
                reminders.firstOrNull()?.daysBeforePayment != defaultReminderDays
        } else {
            // For existing expenses, compare with database values
            val expense = expenseRepository.getRecurringExpenseById(expenseId) ?: return false

            // Compare each field
            if (nameState != expense.name) return true
            if (descriptionState != expense.description) return true
            if (priceState != expense.price.value.toLocalString()) return true
            if (selectedCurrencyOption.currencyCode != expense.price.currencyCode) return true
            if (interval != expense.everyXRecurrence) return true
            if (selectedRecurrence != expense.recurrence) return true
            if (firstPaymentDate != expense.firstPayment) return true
            if (endDate != expense.endDate) return true
            if (notifyForExpense != expense.notifyForExpense) return true
            if (requireManualConfirmation != expense.requireManualConfirmation) return true

            // Compare tags
            val currentSelectedTags = tags.filter { it.second }.map { it.first }.toSet()
            val dbSelectedTags = expense.tags.toSet()
            if (currentSelectedTags != dbSelectedTags) return true

            // Compare reminders
            val currentReminders = reminders.sortedBy { it.daysBeforePayment }
            val dbReminders = expense.reminders.sortedBy { it.daysBeforePayment }

            // Handle the case where DB has no reminders but UI shows default
            val dbRemindersToCompare =
                if (dbReminders.isEmpty() && expense.notifyForExpense) {
                    listOf(Reminder(id = 0, daysBeforePayment = defaultReminderDays))
                } else {
                    dbReminders
                }

            if (currentReminders.size != dbRemindersToCompare.size) return true
            currentReminders.zip(dbRemindersToCompare).forEach { (current, db) ->
                if (current.daysBeforePayment != db.daysBeforePayment) return true
            }

            return false
        }
    }
}
