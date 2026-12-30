package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.Recurrence
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.TimeZone
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class FakePreviewExpenseRepository : IExpenseRepository {
    @OptIn(ExperimentalUuidApi::class)
    private val fakeTags =
        listOf(
            Tag(title = "TagTitle1", color = 0xFF00658F, id = Uuid.random().hashCode()),
            Tag(title = "TagTitle1", color = 0xFF4F616E, id = Uuid.random().hashCode()),
        )
    private val fakeExpense =
        RecurringExpenseData(
            id = 0,
            name = "name",
            description = "description",
            price = CurrencyValue(10f, "EUR"),
            monthlyPrice = CurrencyValue(10f, "EUR"),
            everyXRecurrence = 1,
            recurrence = Recurrence.Monthly,
            tags = fakeTags,
            firstPayment = null,
            notifyForExpense = true,
            reminders = emptyList(),
        )

    override val allRecurringExpenses: Flow<List<RecurringExpenseData>> = flowOf(listOf(fakeExpense))
    override val allRecurringExpensesByPrice: Flow<List<RecurringExpenseData>> = flowOf(listOf(fakeExpense))
    override val allArchivedRecurringExpenses: Flow<List<RecurringExpenseData>> = flowOf(emptyList())
    override val allArchivedRecurringExpensesByPrice: Flow<List<RecurringExpenseData>> = flowOf(emptyList())
    override val allTags: Flow<List<Tag>> = flowOf(fakeTags)
    override val paymentRecords: Flow<Map<Int, Set<Long>>> = flowOf(emptyMap())

    override fun observeRecurringExpense(id: Int): Flow<RecurringExpenseData?> = flowOf(fakeExpense)

    override suspend fun getRecurringExpenseById(id: Int): RecurringExpenseData? {
        return fakeExpense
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
    ) {}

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
    ) {}

    override suspend fun markAsUnpaid(
        expenseId: Int,
        paymentDateEpoch: Long,
    ) {}

    override suspend fun getPaymentRecordsForExpense(expenseId: Int): List<Long> = emptyList()
}
