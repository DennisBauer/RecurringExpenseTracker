package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

class FakeExpenseRepository(
    private val today: LocalDate = DateTimeCalculator.getCurrentLocalDate(),
) : IExpenseRepository {
    private val expenses = mutableMapOf<Int, RecurringExpenseData>()
    var insertCount = 0
        private set
    private val expensesFlow = MutableStateFlow<List<RecurringExpenseData>>(emptyList())

    private val tags = mutableMapOf<Int, Tag>()
    private val tagsFlow = MutableStateFlow<List<Tag>>(emptyList())

    override val paymentRecords = MutableStateFlow<Map<Int, Set<Long>>>(emptyMap())

    private val archivedExpensesFlow = MutableStateFlow<List<RecurringExpenseData>>(emptyList())

    override val allRecurringExpenses: Flow<List<RecurringExpenseData>>
        get() = expensesFlow
    override val allRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
        get() = expensesFlow
    override val allArchivedRecurringExpenses: Flow<List<RecurringExpenseData>>
        get() = archivedExpensesFlow
    override val allArchivedRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
        get() = archivedExpensesFlow
    override val allTags: Flow<List<Tag>>
        get() = tagsFlow

    override fun observeRecurringExpense(id: Int): Flow<RecurringExpenseData?> =
        combine(expensesFlow, archivedExpensesFlow) { active, archived ->
            (active + archived).firstOrNull { it.id == id }
        }

    private fun refreshArchivedFlow() {
        archivedExpensesFlow.value = expenses.values.filter { it.archivedDate != null }
    }

    private fun refreshActiveFlow() {
        expensesFlow.value = expenses.values.filter { it.archivedDate == null }
    }

    override suspend fun getRecurringExpenseById(id: Int): RecurringExpenseData? {
        return expenses[id]
    }

    override suspend fun insert(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long>,
    ): Int {
        insertCount++
        expenses[recurringExpense.id] = recurringExpense
        paidPaymentDates.forEach { markAsPaid(recurringExpense.id, it) }
        refreshActiveFlow()
        refreshArchivedFlow()
        return recurringExpense.id
    }

    override suspend fun update(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long>,
        updatePrices: ((PriceHistory) -> PriceHistory)?,
    ) {
        val current = expenses[recurringExpense.id]
        expenses[recurringExpense.id] =
            if (current == null || updatePrices == null) {
                recurringExpense
            } else {
                recurringExpense.withPriceHistory(updatePrices(current.priceHistory), today)
            }
        paidPaymentDates.forEach { markAsPaid(recurringExpense.id, it) }
        refreshActiveFlow()
        refreshArchivedFlow()
    }

    override suspend fun updatePriceHistory(
        expenseId: Int,
        transform: (PriceHistory) -> PriceHistory,
    ) {
        expenses[expenseId]?.let {
            update(it.withPriceHistory(transform(it.priceHistory), today))
        }
    }

    override suspend fun updateNotificationState(
        expenseId: Int,
        reminders: List<Reminder>,
    ) {
        expenses[expenseId]?.let { update(it.copy(reminders = reminders)) }
    }

    override suspend fun delete(recurringExpense: RecurringExpenseData) {
        expenses.remove(recurringExpense.id)
        refreshActiveFlow()
        refreshArchivedFlow()
    }

    override suspend fun archive(
        expenseId: Int,
        archivedDateEpoch: Long,
    ) {
        expenses[expenseId]?.let {
            expenses[expenseId] =
                it.copy(archivedDate = kotlin.time.Instant.fromEpochMilliseconds(archivedDateEpoch))
        }
        refreshActiveFlow()
        refreshArchivedFlow()
    }

    override suspend fun unarchive(expenseId: Int) {
        expenses[expenseId]?.let {
            expenses[expenseId] = it.copy(archivedDate = null)
        }
        refreshActiveFlow()
        refreshArchivedFlow()
    }

    override suspend fun clearEndDateIfOverdue(
        expenseId: Int,
        now: Instant,
        timeZone: TimeZone,
    ) {
        val existing = expenses[expenseId] ?: return
        val end = existing.endDate ?: return
        if (end < DateTimeCalculator.getEndDateCutoff(now, timeZone)) {
            expenses[expenseId] = existing.copy(endDate = null)
            refreshActiveFlow()
            refreshArchivedFlow()
        }
    }

    override suspend fun autoArchiveExpired(
        now: Instant,
        timeZone: TimeZone,
    ): List<AutoArchiveCandidate> {
        val cutoff = DateTimeCalculator.getEndDateCutoff(now, timeZone)
        val archived = mutableListOf<AutoArchiveCandidate>()
        expenses.keys.toList().forEach { id ->
            val e = expenses[id] ?: return@forEach
            val end = e.endDate ?: return@forEach
            if (e.archivedDate == null && end < cutoff) {
                expenses[id] = e.copy(archivedDate = now)
                archived.add(AutoArchiveCandidate(id = e.id, name = e.name))
            }
        }
        refreshActiveFlow()
        refreshArchivedFlow()
        return archived
    }

    override suspend fun insert(tag: Tag) {
        tags[tag.id] = tag
        tagsFlow.value = tags.values.toList()
    }

    override suspend fun update(tag: Tag) {
        tags[tag.id] = tag
        tagsFlow.value = tags.values.toList()
    }

    override suspend fun delete(tag: Tag) {
        tags.remove(tag.id)
        tagsFlow.value = tags.values.toList()
    }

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

    fun clearExpenses() {
        expenses.clear()
        expensesFlow.value = emptyList()
        archivedExpensesFlow.value = emptyList()
    }

    fun clearTags() {
        tags.clear()
        tagsFlow.value = emptyList()
    }

    fun clearAll() {
        clearExpenses()
        clearTags()
    }
}
