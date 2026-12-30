package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.PriceHistory
import de.dbauer.expensetracker.shared.data.RecurringExpenseData
import de.dbauer.expensetracker.shared.data.Reminder
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.ioDispatcher
import de.dbauer.expensetracker.shared.model.DateTimeCalculator
import de.dbauer.expensetracker.shared.model.currentDateFlow
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

class ExpenseRepository(
    private val recurringExpenseDao: RecurringExpenseDao,
    userPreferencesRepository: IUserPreferencesRepository,
    private val currentTime: () -> Instant = { Clock.System.now() },
) : IExpenseRepository {
    override val allRecurringExpenses: Flow<List<RecurringExpenseData>> =
        recurringExpenseDao.getAllExpenses().toExpenses()

    // Sorted here, because the database doesn't know which price applies today.
    override val allRecurringExpensesByPrice: Flow<List<RecurringExpenseData>> =
        allRecurringExpenses.map { expenses -> expenses.sortedByDescending { it.price.value } }
    override val allArchivedRecurringExpenses: Flow<List<RecurringExpenseData>> =
        recurringExpenseDao.getAllArchivedExpenses().toExpenses()
    override val allArchivedRecurringExpensesByPrice: Flow<List<RecurringExpenseData>> =
        allArchivedRecurringExpenses.map { expenses -> expenses.sortedByDescending { it.price.value } }
    override val allTags: Flow<List<Tag>> =
        recurringExpenseDao.getAllTags().map { tags -> tags.toTags() }
    override val paymentRecords: Flow<Map<Int, Set<Long>>> =
        recurringExpenseDao.observePaymentRecords().map { records ->
            records.groupBy({ it.expenseId }, { it.paymentDate }).mapValues { it.value.toSet() }
        }

    private val defaultCurrency = userPreferencesRepository.defaultCurrency.get()

    override fun observeRecurringExpense(id: Int): Flow<RecurringExpenseData?> =
        combine(recurringExpenseDao.observeExpenseById(id), currentDateFlow(currentTime)) { expense, today ->
            expense?.toRecurringExpenseData(getDefaultCurrencyCode(), today)
        }

    /** Also emits when a new day starts, because another price may apply then. */
    private fun Flow<List<RecurringExpenseWithTagsEntry>>.toExpenses(): Flow<List<RecurringExpenseData>> =
        combine(this, currentDateFlow(currentTime)) { expenses, today ->
            expenses.map { it.toRecurringExpenseData(getDefaultCurrencyCode(), today) }
        }

    override suspend fun getRecurringExpenseById(id: Int): RecurringExpenseData? =
        withContext(ioDispatcher) {
            return@withContext recurringExpenseDao
                .getExpenseById(id)
                ?.toRecurringExpenseData(
                    getDefaultCurrencyCode(),
                    DateTimeCalculator.getCurrentLocalDate(currentTime()),
                )
        }

    override suspend fun insert(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long>,
    ): Int =
        withContext(ioDispatcher) {
            var expenseId = 0
            recurringExpenseDao.runInTransaction {
                expenseId = insertInTransaction(recurringExpense, paidPaymentDates)
            }
            expenseId
        }

    private suspend fun insertInTransaction(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long>,
    ): Int {
        val expenseId =
            recurringExpenseDao
                .insert(
                    recurringExpense.toEntryRecurringExpense(
                        defaultCurrencyCode = getDefaultCurrencyCode(),
                        uuid = newEntryUuid(),
                        modifiedAt = now(),
                    ),
                ).toInt()
        recurringExpense.tags.forEach {
            recurringExpenseDao.upsert(ExpenseTagCrossRefEntry(expenseId, it.id))
        }
        recurringExpense.reminders.forEach { reminder ->
            recurringExpenseDao.insertReminder(reminder.toReminderEntry(expenseId))
        }
        recurringExpense.priceHistory.toPriceChangeEntries(expenseId).forEach {
            recurringExpenseDao.insertPriceChange(it)
        }
        markAsPaidInTransaction(expenseId, paidPaymentDates)
        return expenseId
    }

    override suspend fun update(
        recurringExpense: RecurringExpenseData,
        paidPaymentDates: List<Long>,
        updatePrices: ((PriceHistory) -> PriceHistory)?,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.runInTransaction {
            val current = recurringExpenseDao.getExpenseById(recurringExpense.id)
            if (current == null) {
                // Another device deleted it while it was edited here. The edit is newer.
                insertInTransaction(
                    recurringExpense.copy(reminders = recurringExpense.reminders.map { it.copy(id = 0) }),
                    paidPaymentDates,
                )
                return@runInTransaction
            }
            val priceHistory = updatePrices?.invoke(current.toPriceHistory()) ?: recurringExpense.priceHistory
            recurringExpenseDao.update(
                recurringExpense
                    .copy(priceHistory = priceHistory)
                    .toEntryRecurringExpense(
                        defaultCurrencyCode = getDefaultCurrencyCode(),
                        uuid = current.expense.uuid,
                        modifiedAt = nowOrAfter(current.expense.modifiedAt),
                    ).copy(archivedDate = current.expense.archivedDate),
            )

            val currentTagIds = current.tags.map { it.id }.toSet()
            val newTagIds = recurringExpense.tags.map { it.id }.toSet()

            // Tags to add
            recurringExpense.tags.filterNot { it.id in currentTagIds }.forEach { newTag ->
                recurringExpenseDao.upsert(ExpenseTagCrossRefEntry(recurringExpense.id, newTag.id))
            }
            // Tags to remove
            current.tags.filterNot { it.id in newTagIds }.forEach { oldTag ->
                recurringExpenseDao.delete(ExpenseTagCrossRefEntry(recurringExpense.id, oldTag.id))
            }

            replaceReminders(recurringExpense.id, recurringExpense.reminders)
            replacePriceChanges(recurringExpense.id, priceHistory)
            markAsPaidInTransaction(recurringExpense.id, paidPaymentDates)
        }
    }

    override suspend fun updatePriceHistory(
        expenseId: Int,
        transform: (PriceHistory) -> PriceHistory,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.runInTransaction {
            // A sync may have removed the expense.
            val current = recurringExpenseDao.getExpenseById(expenseId) ?: return@runInTransaction
            val currentHistory = current.toPriceHistory()
            val newHistory = transform(currentHistory)
            if (newHistory == currentHistory) return@runInTransaction
            recurringExpenseDao.setInitialPrice(
                id = expenseId,
                price = newHistory.initialPrice,
                modifiedAt = nowOrAfter(current.expense.modifiedAt),
            )
            replacePriceChanges(expenseId, newHistory)
        }
    }

    private suspend fun replacePriceChanges(
        expenseId: Int,
        history: PriceHistory,
    ) {
        recurringExpenseDao.deleteAllPriceChangesForExpenseId(expenseId)
        history.toPriceChangeEntries(expenseId).forEach { recurringExpenseDao.insertPriceChange(it) }
    }

    override suspend fun updateNotificationState(
        expenseId: Int,
        reminders: List<Reminder>,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.runInTransaction {
            // A sync may have removed the expense.
            if (recurringExpenseDao.getExpenseById(expenseId) == null) return@runInTransaction
            val current = recurringExpenseDao.getRemindersForExpense(expenseId)
            if (current.isEmpty()) {
                // Only new ones, which remember the default notification. Others were removed by a sync.
                reminders.filter { it.id == 0 }.forEach {
                    recurringExpenseDao.insertReminder(it.toReminderEntry(expenseId))
                }
            }
            // A sync may also have changed the reminders and gives them new ids, so the days are compared.
            current.forEach { entry ->
                reminders.firstOrNull { it.daysBeforePayment == entry.daysBeforePayment }?.let {
                    recurringExpenseDao.updateReminder(
                        entry.copy(lastNotificationDate = it.lastNotificationDate?.toEpochMilliseconds()),
                    )
                }
            }
        }
    }

    private suspend fun replaceReminders(
        expenseId: Int,
        reminders: List<Reminder>,
    ) {
        val currentReminders = recurringExpenseDao.getRemindersForExpense(expenseId)
        val currentReminderIds = currentReminders.map { it.id }.toSet()
        val newReminderIds = reminders.map { it.id }.toSet()

        // Reminders to add. A sync gives them new ids, so the ones from an open edit screen may be gone.
        reminders.filter { it.id !in currentReminderIds }.forEach { newReminder ->
            recurringExpenseDao.insertReminder(newReminder.copy(id = 0).toReminderEntry(expenseId))
        }
        // Reminders to update
        reminders.filter { it.id in currentReminderIds }.forEach { reminder ->
            recurringExpenseDao.updateReminder(reminder.toReminderEntry(expenseId))
        }
        // Reminders to remove
        currentReminders.filterNot { it.id in newReminderIds }.forEach { oldReminder ->
            recurringExpenseDao.deleteReminder(oldReminder)
        }
    }

    override suspend fun delete(recurringExpense: RecurringExpenseData) =
        withContext(ioDispatcher) {
            recurringExpenseDao.runInTransaction {
                recurringExpenseDao.getExpenseById(recurringExpense.id)?.expense?.let { expense ->
                    val payments = recurringExpenseDao.getPaymentRecordsForExpense(expense.id)
                    // Syncing also compares the deletion with paid marks that were removed.
                    val unmarked =
                        recurringExpenseDao.getDeletions().filter {
                            it.kind == DeletionKind.PAYMENT && it.entryKey.startsWith("${expense.uuid}|")
                        }
                    val lastChange =
                        maxOf(
                            expense.modifiedAt,
                            payments.maxOfOrNull { it.markedAt } ?: 0,
                            unmarked.maxOfOrNull { it.deletedAt } ?: 0,
                        )
                    recurringExpenseDao.upsertDeletion(
                        DeletionEntry(DeletionKind.EXPENSE, expense.uuid, nowOrAfter(lastChange)),
                    )
                }
                recurringExpenseDao.deleteExpense(recurringExpense.id)
                recurringExpenseDao.deleteAllCrossRefForExpenseId(recurringExpense.id)
                recurringExpenseDao.deleteAllRemindersForExpenseId(recurringExpense.id)
                recurringExpenseDao.deleteAllPaymentRecordsForExpenseId(recurringExpense.id)
                recurringExpenseDao.deleteAllPriceChangesForExpenseId(recurringExpense.id)
            }
        }

    override suspend fun archive(
        expenseId: Int,
        archivedDateEpoch: Long,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.setArchivedDate(expenseId, archivedDateEpoch, modifiedAt = now())
    }

    override suspend fun unarchive(expenseId: Int) =
        withContext(ioDispatcher) {
            recurringExpenseDao.setArchivedDate(expenseId, null, modifiedAt = now())
        }

    override suspend fun clearEndDateIfOverdue(
        expenseId: Int,
        now: Instant,
        timeZone: TimeZone,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.clearEndDateIfOverdue(
            id = expenseId,
            endDateCutoff = DateTimeCalculator.getEndDateCutoff(now, timeZone).toEpochMilliseconds(),
            now = now.toEpochMilliseconds(),
        )
    }

    override suspend fun autoArchiveExpired(
        now: Instant,
        timeZone: TimeZone,
    ): List<AutoArchiveCandidate> =
        withContext(ioDispatcher) {
            val cutoff = DateTimeCalculator.getEndDateCutoff(now, timeZone).toEpochMilliseconds()
            var candidates = emptyList<AutoArchiveCandidate>()
            // Two checks at the same time must not both report the same expense.
            recurringExpenseDao.runInTransaction {
                candidates = recurringExpenseDao.getExpensesToAutoArchive(cutoff)
                candidates.forEach { candidate ->
                    recurringExpenseDao.autoArchive(candidate.id, now.toEpochMilliseconds())
                }
            }
            candidates
        }

    override suspend fun insert(tag: Tag) {
        withContext(ioDispatcher) {
            recurringExpenseDao.insert(tag.toTagEntry(uuid = newEntryUuid(), modifiedAt = now()))
        }
    }

    override suspend fun update(tag: Tag) =
        withContext(ioDispatcher) {
            recurringExpenseDao.runInTransaction {
                val current = recurringExpenseDao.getTag(tag.id)
                if (current == null) {
                    // Another device deleted it while it was edited here. The edit is newer.
                    recurringExpenseDao.insert(
                        tag.copy(id = 0).toTagEntry(uuid = newEntryUuid(), modifiedAt = now()),
                    )
                } else {
                    recurringExpenseDao.updateTag(
                        id = tag.id,
                        title = tag.title,
                        color = tag.color,
                        modifiedAt = nowOrAfter(current.modifiedAt),
                    )
                }
            }
        }

    override suspend fun delete(tag: Tag) =
        withContext(ioDispatcher) {
            recurringExpenseDao.runInTransaction {
                recurringExpenseDao.getTag(tag.id)?.let {
                    recurringExpenseDao.upsertDeletion(
                        DeletionEntry(DeletionKind.TAG, it.uuid, nowOrAfter(it.modifiedAt)),
                    )
                }
                recurringExpenseDao.deleteTag(tag.id)
                recurringExpenseDao.deleteAllCrossRefForTagId(tag.id)
            }
        }

    override suspend fun markAsPaid(
        expenseId: Int,
        paymentDateEpoch: Long,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.runInTransaction { markAsPaidInTransaction(expenseId, listOf(paymentDateEpoch)) }
    }

    /**
     * Not a change of the expense: syncing compares paid marks on their own, so that marking a payment
     * as paid never overrides an edit made on another device.
     */
    private suspend fun markAsPaidInTransaction(
        expenseId: Int,
        paymentDates: List<Long>,
    ) {
        if (paymentDates.isEmpty()) return
        // A sync may have removed the expense.
        val uuid = recurringExpenseDao.getExpenseUuid(expenseId) ?: return
        val alreadyPaid = recurringExpenseDao.getPaymentRecordsForExpense(expenseId).map { it.paymentDate }.toSet()
        val deletions =
            recurringExpenseDao
                .getDeletions()
                .filter { it.kind == DeletionKind.PAYMENT }
                .associateBy { it.entryKey }
        paymentDates.distinct().filterNot { it in alreadyPaid }.forEach { paymentDate ->
            val deletion = deletions[paymentDeletionKey(uuid, paymentDate)]
            recurringExpenseDao.insertPaymentRecord(
                PaymentRecordEntry(
                    expenseId = expenseId,
                    paymentDate = paymentDate,
                    markedAt = nowOrAfter(deletion?.deletedAt ?: 0),
                ),
            )
            deletion?.let { recurringExpenseDao.deleteDeletion(it.kind, it.entryKey) }
        }
    }

    override suspend fun markAsUnpaid(
        expenseId: Int,
        paymentDateEpoch: Long,
    ) = withContext(ioDispatcher) {
        recurringExpenseDao.runInTransaction {
            val record = recurringExpenseDao.getPaymentRecord(expenseId, paymentDateEpoch)
            if (record != null) {
                recurringExpenseDao.deletePaymentRecord(record)
                recurringExpenseDao.getExpenseUuid(expenseId)?.let { uuid ->
                    recurringExpenseDao.upsertDeletion(
                        DeletionEntry(
                            kind = DeletionKind.PAYMENT,
                            entryKey = paymentDeletionKey(uuid, paymentDateEpoch),
                            deletedAt = nowOrAfter(record.markedAt),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun getPaymentRecordsForExpense(expenseId: Int): List<Long> =
        withContext(ioDispatcher) {
            recurringExpenseDao.getPaymentRecordsForExpense(expenseId).map { it.paymentDate }
        }

    private suspend fun RecurringExpenseDao.getTag(id: Int): TagEntry? = getTags().firstOrNull { it.id == id }

    /**
     * Syncing keeps the newest change. What the user just did has to count as newer than the
     * version they saw, even if another device wrote it and its clock is ahead.
     */
    private fun nowOrAfter(previousChange: Long): Long = maxOf(now(), previousChange + 1)

    private fun now(): Long = currentTime().toEpochMilliseconds()

    private suspend fun getDefaultCurrencyCode(): String {
        return defaultCurrency.first().ifBlank { getSystemCurrencyCode() }
    }
}
