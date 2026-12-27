package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

interface IExpenseRepository {
    val allRecurringExpenses: Flow<List<RecurringExpenseData>>
    val allRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
    val allArchivedRecurringExpenses: Flow<List<RecurringExpenseData>>
    val allArchivedRecurringExpensesByPrice: Flow<List<RecurringExpenseData>>
    val allTags: Flow<List<Tag>>

    suspend fun getRecurringExpenseById(id: Int): RecurringExpenseData?

    suspend fun insert(recurringExpense: RecurringExpenseData)

    suspend fun update(recurringExpense: RecurringExpenseData)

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
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    )

    /**
     * Archives all expenses whose end date is over in [timeZone]. The end date is the last active day.
     *
     * @return the expenses that were archived by this call
     */
    suspend fun autoArchiveExpired(
        now: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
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
