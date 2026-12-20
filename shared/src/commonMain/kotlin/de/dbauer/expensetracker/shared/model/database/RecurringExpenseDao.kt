package de.dbauer.expensetracker.shared.model.database

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringExpenseDao {
    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE archivedDate IS NULL")
    fun getAllExpenses(): Flow<List<RecurringExpenseWithTagsEntry>>

    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE archivedDate IS NULL ORDER BY price DESC")
    fun getAllExpensesByPrice(): Flow<List<RecurringExpenseWithTagsEntry>>

    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE archivedDate IS NOT NULL ORDER BY archivedDate DESC")
    fun getAllArchivedExpenses(): Flow<List<RecurringExpenseWithTagsEntry>>

    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE archivedDate IS NOT NULL ORDER BY price DESC")
    fun getAllArchivedExpensesByPrice(): Flow<List<RecurringExpenseWithTagsEntry>>

    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE id = :id")
    suspend fun getExpenseById(id: Int): RecurringExpenseWithTagsEntry?

    @Query("UPDATE recurring_expenses SET archivedDate = :archivedDate, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setArchivedDate(
        id: Int,
        archivedDate: Long?,
        modifiedAt: Long,
    )

    /**
     * Leaves modifiedAt untouched: every device archives ended expenses on its own, which must not
     * look newer than a change the user made.
     */
    @Query("UPDATE recurring_expenses SET archivedDate = :archivedDate WHERE id = :id")
    suspend fun autoArchive(
        id: Int,
        archivedDate: Long,
    )

    @Query("UPDATE recurring_expenses SET modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setModifiedAt(
        id: Int,
        modifiedAt: Long,
    )

    @Query(
        "SELECT id, name FROM recurring_expenses WHERE endDate IS NOT NULL AND endDate <= :now AND archivedDate IS NULL",
    )
    suspend fun getExpensesToAutoArchive(now: Long): List<AutoArchiveCandidate>

    @Query(
        "UPDATE recurring_expenses SET endDate = NULL, modifiedAt = :now " +
            "WHERE id = :id AND endDate IS NOT NULL AND endDate <= :now",
    )
    suspend fun clearEndDateIfOverdue(
        id: Int,
        now: Long,
    )

    @Transaction
    @Query("SELECT * FROM tags")
    fun getAllTags(): Flow<List<TagEntry>>

    @Transaction
    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun getTagById(id: Int): TagEntry

    @Insert
    suspend fun insert(recurringExpense: RecurringExpenseEntry): Long

    @Update
    suspend fun update(recurringExpense: RecurringExpenseEntry)

    @Query("DELETE FROM recurring_expenses WHERE id = :id")
    suspend fun deleteExpense(id: Int)

    @Insert
    suspend fun insert(tag: TagEntry): Long

    @Query("UPDATE tags SET title = :title, color = :color, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun updateTag(
        id: Int,
        title: String,
        color: Long,
        modifiedAt: Long,
    )

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: Int)

    @Upsert()
    suspend fun upsert(expenseTagCrossRef: ExpenseTagCrossRefEntry)

    @Delete
    suspend fun delete(expenseTagCrossRef: ExpenseTagCrossRefEntry)

    @Query("DELETE FROM ExpenseTagCrossRef WHERE tagId = :tagId")
    suspend fun deleteAllCrossRefForTagId(tagId: Int)

    @Query("DELETE FROM ExpenseTagCrossRef WHERE expenseId = :expenseId")
    suspend fun deleteAllCrossRefForExpenseId(expenseId: Int)

    @Insert
    suspend fun insertReminder(reminder: ReminderEntry): Long

    @Update
    suspend fun updateReminder(reminder: ReminderEntry)

    @Delete
    suspend fun deleteReminder(reminder: ReminderEntry)

    @Query("DELETE FROM reminders WHERE expenseId = :expenseId")
    suspend fun deleteAllRemindersForExpenseId(expenseId: Int)

    @Query("SELECT * FROM reminders WHERE expenseId = :expenseId")
    suspend fun getRemindersForExpense(expenseId: Int): List<ReminderEntry>

    @Insert
    suspend fun insertPaymentRecord(paymentRecord: PaymentRecordEntry): Long

    @Delete
    suspend fun deletePaymentRecord(paymentRecord: PaymentRecordEntry)

    @Query("SELECT * FROM payment_records WHERE expenseId = :expenseId")
    suspend fun getPaymentRecordsForExpense(expenseId: Int): List<PaymentRecordEntry>

    @Query("SELECT * FROM payment_records WHERE expenseId = :expenseId AND paymentDate = :paymentDate LIMIT 1")
    suspend fun getPaymentRecord(
        expenseId: Int,
        paymentDate: Long,
    ): PaymentRecordEntry?

    @Query("DELETE FROM payment_records WHERE expenseId = :expenseId")
    suspend fun deleteAllPaymentRecordsForExpenseId(expenseId: Int)

    @Transaction
    @Query("SELECT * FROM recurring_expenses ORDER BY id")
    suspend fun getActiveAndArchivedExpenses(): List<RecurringExpenseWithTagsEntry>

    @Query("SELECT * FROM tags ORDER BY id")
    suspend fun getTags(): List<TagEntry>

    @Query("SELECT * FROM payment_records ORDER BY id")
    suspend fun getPaymentRecords(): List<PaymentRecordEntry>

    @Query("DELETE FROM recurring_expenses")
    suspend fun deleteAllExpenses()

    @Query("DELETE FROM tags")
    suspend fun deleteAllTags()

    @Query("DELETE FROM ExpenseTagCrossRef")
    suspend fun deleteAllCrossRefs()

    @Query("DELETE FROM reminders")
    suspend fun deleteAllReminders()

    @Query("DELETE FROM payment_records")
    suspend fun deleteAllPaymentRecords()

    /** Expenses without a currency code use the default currency, also when it changes later. */
    @Query("UPDATE recurring_expenses SET currencyCode = '' WHERE currencyCode = :currencyCode")
    suspend fun followDefaultCurrency(currencyCode: String)

    @Transaction
    suspend fun getBackupSnapshot(): BackupSnapshot =
        BackupSnapshot(
            expenses = getActiveAndArchivedExpenses(),
            tags = getTags(),
            payments = getPaymentRecords(),
        )

    /** Replaces all user data. If anything fails, the transaction keeps the previous data. */
    @Transaction
    suspend fun replaceAll(
        tags: List<TagEntry>,
        expenses: List<ExpenseToRestore>,
    ) {
        deleteAllPaymentRecords()
        deleteAllReminders()
        deleteAllCrossRefs()
        deleteAllExpenses()
        deleteAllTags()

        val tagIds = tags.associate { it.uuid to insert(it).toInt() }
        expenses.forEach { item ->
            val expenseId = insert(item.expense).toInt()
            item.tagUuids.mapNotNull { tagIds[it] }.forEach { tagId ->
                upsert(ExpenseTagCrossRefEntry(expenseId, tagId))
            }
            item.reminders.forEach { insertReminder(it.copy(expenseId = expenseId)) }
            item.payments.forEach { insertPaymentRecord(it.copy(expenseId = expenseId)) }
        }
    }
}
