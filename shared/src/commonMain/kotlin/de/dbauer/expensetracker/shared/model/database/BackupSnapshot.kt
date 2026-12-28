package de.dbauer.expensetracker.shared.model.database

/** All user data of the database, read in one transaction. */
data class BackupSnapshot(
    val expenses: List<RecurringExpenseWithTagsEntry>,
    val tags: List<TagEntry>,
    val payments: List<PaymentRecordEntry>,
    val deletions: List<DeletionEntry> = emptyList(),
)

/** An expense with its related entries, which are linked to it when it gets its new id. */
data class ExpenseToRestore(
    val expense: RecurringExpenseEntry,
    val tagUuids: List<String>,
    val reminders: List<ReminderEntry>,
    val payments: List<PaymentRecordEntry>,
    val priceChanges: List<PriceChangeEntry> = emptyList(),
)
