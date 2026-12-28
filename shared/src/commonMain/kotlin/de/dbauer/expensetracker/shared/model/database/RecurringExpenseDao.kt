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
    @Query("SELECT * FROM recurring_expenses WHERE archivedDate IS NOT NULL ORDER BY archivedDate DESC")
    fun getAllArchivedExpenses(): Flow<List<RecurringExpenseWithTagsEntry>>

    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE id = :id")
    suspend fun getExpenseById(id: Int): RecurringExpenseWithTagsEntry?

    @Transaction
    @Query("SELECT * FROM recurring_expenses WHERE id = :id")
    fun observeExpenseById(id: Int): Flow<RecurringExpenseWithTagsEntry?>

    /** Newer than the version it replaces even if the clock of this device is behind. */
    @Query(
        "UPDATE recurring_expenses SET archivedDate = :archivedDate, " +
            "modifiedAt = MAX(:modifiedAt, modifiedAt + 1) WHERE id = :id",
    )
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
        "SELECT id, name FROM recurring_expenses " +
            "WHERE endDate IS NOT NULL AND endDate < :endDateCutoff AND archivedDate IS NULL",
    )
    suspend fun getExpensesToAutoArchive(endDateCutoff: Long): List<AutoArchiveCandidate>

    @Query(
        "UPDATE recurring_expenses SET endDate = NULL, modifiedAt = MAX(:now, modifiedAt + 1) " +
            "WHERE id = :id AND endDate IS NOT NULL AND endDate < :endDateCutoff",
    )
    suspend fun clearEndDateIfOverdue(
        id: Int,
        endDateCutoff: Long,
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
    suspend fun insertPriceChange(priceChange: PriceChangeEntry): Long

    @Query("DELETE FROM price_changes")
    suspend fun deleteAllPriceChanges()

    @Query("DELETE FROM price_changes WHERE expenseId = :expenseId")
    suspend fun deleteAllPriceChangesForExpenseId(expenseId: Int)

    @Query("UPDATE recurring_expenses SET price = :price, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setInitialPrice(
        id: Int,
        price: Float,
        modifiedAt: Long,
    )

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
            deletions = getDeletions(),
        )

    @Query("SELECT uuid FROM recurring_expenses WHERE id = :id")
    suspend fun getExpenseUuid(id: Int): String?

    /** Joining a sync file: the same expense on two devices has to get the same uuid. */
    @Query("UPDATE recurring_expenses SET uuid = :newUuid WHERE uuid = :oldUuid")
    suspend fun changeExpenseUuid(
        oldUuid: String,
        newUuid: String,
    )

    @Query("UPDATE tags SET uuid = :newUuid WHERE uuid = :oldUuid")
    suspend fun changeTagUuid(
        oldUuid: String,
        newUuid: String,
    )

    @Query("SELECT * FROM sync_deletions")
    suspend fun getDeletions(): List<DeletionEntry>

    @Upsert
    suspend fun upsertDeletion(deletion: DeletionEntry)

    @Query("DELETE FROM sync_deletions WHERE kind = :kind AND entryKey = :entryKey")
    suspend fun deleteDeletion(
        kind: String,
        entryKey: String,
    )

    @Query("DELETE FROM sync_deletions")
    suspend fun deleteAllDeletions()

    /** Emits when anything that is part of the synced data changes. */
    @Transaction
    @Query("SELECT * FROM recurring_expenses")
    fun observeActiveAndArchivedExpenses(): Flow<List<RecurringExpenseWithTagsEntry>>

    @Query("SELECT * FROM payment_records")
    fun observePaymentRecords(): Flow<List<PaymentRecordEntry>>

    @Query("SELECT * FROM sync_deletions")
    fun observeDeletions(): Flow<List<DeletionEntry>>

    /** The opposite of [followDefaultCurrency]: the expenses keep [currencyCode] when the default changes. */
    @Query("UPDATE recurring_expenses SET currencyCode = :currencyCode WHERE currencyCode = ''")
    suspend fun keepCurrency(currencyCode: String)

    @Insert
    suspend fun insertSafetyCopy(copy: SafetyCopyEntry): Long

    @Query("SELECT * FROM sync_safety_copies ORDER BY id DESC")
    suspend fun getSafetyCopies(): List<SafetyCopyEntry>

    @Query("SELECT * FROM sync_safety_copies WHERE id = :id")
    suspend fun getSafetyCopy(id: Int): SafetyCopyEntry?

    /** Counted separately, so that ordinary changes never push out a copy made before a big one. */
    @Query(
        "DELETE FROM sync_safety_copies WHERE id NOT IN " +
            "(SELECT id FROM sync_safety_copies WHERE reason = 'changes' ORDER BY id DESC LIMIT :keepChanges) " +
            "AND id NOT IN " +
            "(SELECT id FROM sync_safety_copies WHERE reason != 'changes' ORDER BY id DESC LIMIT :keepOthers)",
    )
    suspend fun deleteSafetyCopiesBeyond(
        keepChanges: Int,
        keepOthers: Int,
    )

    /**
     * Applies the changes sync merged in, keeping the local ids of everything that stays so that
     * notifications and the widget are not affected. Notification times of reminders are local and
     * survive. If anything fails, the transaction keeps the previous data.
     *
     * Does nothing and returns false if the data is not [expected] anymore, because the user changed
     * something after it was read.
     */
    @Transaction
    suspend fun applySync(
        expected: BackupSnapshot,
        safetyCopy: SafetyCopyEntry?,
        tags: List<TagEntry>,
        removedTagUuids: Set<String>,
        expenses: List<ExpenseToRestore>,
        removedExpenseUuids: Set<String>,
        deletions: List<DeletionEntry>,
    ): Boolean {
        if (getBackupSnapshot() != expected) return false
        safetyCopy?.let { insertSafetyCopy(it) }

        val existingTags = getTags().associateBy { it.uuid }
        existingTags.values.filter { it.uuid in removedTagUuids }.forEach {
            deleteAllCrossRefForTagId(it.id)
            deleteTag(it.id)
        }
        val tagIds = existingTags.filterKeys { it !in removedTagUuids }.mapValues { it.value.id }.toMutableMap()
        tags.forEach { tag ->
            val current = existingTags[tag.uuid]
            if (current == null) {
                tagIds[tag.uuid] = insert(tag.copy(id = 0)).toInt()
            } else {
                updateTag(current.id, tag.title, tag.color, tag.modifiedAt)
            }
        }

        val existing = getActiveAndArchivedExpenses().associateBy { it.expense.uuid }
        existing.values.filter { it.expense.uuid in removedExpenseUuids }.forEach {
            val id = it.expense.id
            deleteAllPaymentRecordsForExpenseId(id)
            deleteAllRemindersForExpenseId(id)
            deleteAllPriceChangesForExpenseId(id)
            deleteAllCrossRefForExpenseId(id)
            deleteExpense(id)
        }
        expenses.forEach { item ->
            val current = existing[item.expense.uuid]
            val id =
                if (current == null) {
                    insert(item.expense.copy(id = 0)).toInt()
                } else {
                    update(item.expense.copy(id = current.expense.id))
                    current.expense.id
                }
            deleteAllCrossRefForExpenseId(id)
            item.tagUuids
                .mapNotNull { tagIds[it] }
                .distinct()
                .forEach { upsert(ExpenseTagCrossRefEntry(id, it)) }

            val unmatched = getRemindersForExpense(id).toMutableList()
            deleteAllRemindersForExpenseId(id)
            item.reminders.forEach { reminder ->
                val match = unmatched.firstOrNull { it.daysBeforePayment == reminder.daysBeforePayment }
                match?.let(unmatched::remove)
                insertReminder(
                    reminder.copy(
                        id = 0,
                        expenseId = id,
                        lastNotificationDate = match?.lastNotificationDate ?: reminder.lastNotificationDate,
                    ),
                )
            }

            deleteAllPaymentRecordsForExpenseId(id)
            item.payments.forEach { insertPaymentRecord(it.copy(id = 0, expenseId = id)) }

            deleteAllPriceChangesForExpenseId(id)
            item.priceChanges.forEach { insertPriceChange(it.copy(id = 0, expenseId = id)) }
        }

        deleteAllDeletions()
        deletions.forEach { upsertDeletion(it) }
        return true
    }

    /** Syncing must never see a change that is only half saved. */
    @Transaction
    suspend fun runInTransaction(block: suspend () -> Unit) = block()

    /** Replaces all user data. If anything fails, the transaction keeps the previous data. */
    @Transaction
    suspend fun replaceAll(
        tags: List<TagEntry>,
        expenses: List<ExpenseToRestore>,
    ) {
        // A restore starts over, so deletions made before it must not remove anything restored.
        deleteAllDeletions()
        deleteAllPaymentRecords()
        deleteAllReminders()
        deleteAllPriceChanges()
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
            item.priceChanges.forEach { insertPriceChange(it.copy(expenseId = expenseId)) }
        }
    }
}
