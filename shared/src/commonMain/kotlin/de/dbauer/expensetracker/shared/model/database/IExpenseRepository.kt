package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.systemTimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

interface IExpenseRepository {
    val allRecurringExpenses: Flow<List<RecurringExpenseData>>
    val allRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
    val allArchivedRecurringExpenses: Flow<List<RecurringExpenseData>>
    val allArchivedRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
    val allTags: Flow<List<Tag>>

    /** Days marked as paid (epoch milliseconds), by the id of the expense. */
    val paymentRecords: Flow<Map<Int, Set<Long>>>

    /** Emits null if the expense doesn't exist (anymore). */
    fun observeRecurringExpense(id: Int): Flow<RecurringExpenseData?>

    suspend fun getRecurringExpenseById(id: Int): RecurringExpenseData?

    /** Also marks the payments of [paidPaymentDates] as paid. Either everything is saved or nothing. Returns the id. */
    suspend fun insert(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long> = emptyList(),
    ): Int

    /**
     * Also marks the payments of [paidPaymentDates] as paid. Either everything is saved or nothing.
     *
     * Keeps the saved archive date, because it can change while the expense is edited. Use [archive] and
     * [unarchive] to change it.
     *
     * @param updatePrices changes the saved prices, which can also change while the expense is edited. If it
     * is null, or the expense doesn't exist anymore, the prices of [recurringExpense] are saved.
     */
    suspend fun update(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long> = emptyList(),
        updatePrices: ((PriceHistory) -> PriceHistory)? = null,
    )

    /** Changes only the prices. Does nothing if the expense doesn't exist (anymore). */
    suspend fun updatePriceHistory(
        expenseId: Int,
        transform: (PriceHistory) -> PriceHistory,
    )

    /**
     * Stores when reminders were last shown. Unlike [update] this does not count as a change made
     * by the user.
     */
    suspend fun updateNotificationState(
        expenseId: Int,
        reminders: List<Reminder>,
    )

    suspend fun delete(recurringExpense: RecurringExpenseData)

    suspend fun archive(
        expenseId: Int,
        archivedDateEpoch: Long,
    )

    suspend fun unarchive(expenseId: Int)

    /** Removes the end date if that day is over in [timeZone]. */
    suspend fun clearEndDateIfOverdue(
        expenseId: Int,
        now: Instant,
        timeZone: TimeZone = systemTimeZone(),
    )

    /**
     * Archives all expenses whose end date is over in [timeZone]. The end date is the last active day.
     *
     * @return the expenses that were archived by this call
     */
    suspend fun autoArchiveExpired(
        now: Instant,
        timeZone: TimeZone = systemTimeZone(),
    ): List<AutoArchiveCandidate>

    suspend fun insert(tag: Tag)

    suspend fun update(tag: Tag)

    suspend fun delete(tag: Tag)

    suspend fun markAsPaid(
        expenseId: Int,
        paymentDateEpoch: Long,
    )

    suspend fun markAsUnpaid(
        expenseId: Int,
        paymentDateEpoch: Long,
    )

    suspend fun getPaymentRecordsForExpense(expenseId: Int): List<Long>
}
