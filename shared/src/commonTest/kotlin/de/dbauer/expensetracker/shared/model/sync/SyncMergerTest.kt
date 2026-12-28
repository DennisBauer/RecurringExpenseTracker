package de.dbauer.expensetracker.shared.model.sync

import de.dbauer.expensetracker.shared.model.backup.BackupContent
import de.dbauer.expensetracker.shared.model.backup.BackupDeletion
import de.dbauer.expensetracker.shared.model.backup.BackupExpense
import de.dbauer.expensetracker.shared.model.backup.BackupPaymentMark
import de.dbauer.expensetracker.shared.model.backup.BackupPriceChange
import de.dbauer.expensetracker.shared.model.backup.BackupReminder
import de.dbauer.expensetracker.shared.model.backup.BackupSettings
import de.dbauer.expensetracker.shared.model.backup.BackupSyncInfo
import de.dbauer.expensetracker.shared.model.backup.BackupTag
import de.dbauer.expensetracker.shared.model.database.DeletionKind
import de.dbauer.expensetracker.shared.model.database.paymentDeletionKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class SyncMergerTest {
    private fun at(seconds: Long) = Instant.fromEpochSeconds(seconds)

    private fun expense(
        uuid: String,
        modifiedAt: Long,
        name: String = uuid,
        price: Float = 1f,
        payments: Map<Long, Long> = emptyMap(),
        tags: List<String> = emptyList(),
    ) = BackupExpense(
        uuid = uuid,
        modifiedAt = at(modifiedAt),
        name = name,
        price = price,
        currency = "EUR",
        recurrence = "monthly",
        tagUuids = tags,
        payments = payments.keys.map(::at),
        paymentMarks = payments.map { (date, markedAt) -> BackupPaymentMark(at(date), at(markedAt)) },
    )

    private fun tag(
        uuid: String,
        modifiedAt: Long,
        title: String = uuid,
    ) = BackupTag(uuid, at(modifiedAt), title, 1)

    private fun deletion(
        kind: String,
        key: String,
        at: Long,
    ) = BackupDeletion(kind, key, at(at))

    private fun content(
        expenses: List<BackupExpense> = emptyList(),
        tags: List<BackupTag> = emptyList(),
        deletions: List<BackupDeletion> = emptyList(),
    ) = BackupContent(
        expenses = expenses,
        tags = tags,
        sync =
            BackupSyncInfo(
                deletions = deletions,
            ),
    )

    /** Everything that has to be equal on every device. */
    private fun BackupContent.comparable() = copy(createdAt = null, appVersion = null).normalized()

    private fun assertMergesIdentically(
        a: BackupContent,
        b: BackupContent,
    ): BackupContent {
        val merged = SyncMerger.merge(a, b)
        assertEquals(SyncMerger.merge(b, a).comparable(), merged.comparable(), "order must not matter")
        assertEquals(
            merged.comparable(),
            SyncMerger.merge(merged, a).comparable(),
            "merging again changes nothing",
        )
        assertEquals(
            merged.comparable(),
            SyncMerger.merge(merged, b).comparable(),
            "merging again changes nothing",
        )
        return merged
    }

    @Test
    fun `the prices belong to the expense and the newest edit wins`() {
        val older = expense("a", 10).copy(priceChanges = listOf(BackupPriceChange(at(100), 5f)))
        val newer = expense("a", 20).copy(priceChanges = listOf(BackupPriceChange(at(200), 7f)))
        val merged = assertMergesIdentically(content(listOf(older)), content(listOf(newer)))
        assertEquals(newer.priceChanges, merged.expenses.single().priceChanges)
    }

    @Test
    fun `the order of price changes does not matter`() {
        val changes = listOf(BackupPriceChange(at(100), 5f), BackupPriceChange(at(200), 7f))
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 10).copy(priceChanges = changes))),
                content(listOf(expense("a", 10).copy(priceChanges = changes.reversed()))),
            )
        assertEquals(changes, merged.expenses.single().priceChanges)
    }

    @Test
    fun `entries of both sides are combined`() {
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 1)), listOf(tag("t1", 1))),
                content(listOf(expense("b", 1)), listOf(tag("t2", 1))),
            )
        assertEquals(listOf("a", "b"), merged.expenses.map { it.uuid })
        assertEquals(listOf("t1", "t2"), merged.tags.map { it.uuid })
    }

    @Test
    fun `the newest edit wins`() {
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 10, price = 5f))),
                content(listOf(expense("a", 20, price = 7f))),
            )
        assertEquals(7f, merged.expenses.single().price)
    }

    @Test
    fun `equal times with different content end up the same on both devices`() {
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 10, name = "phone"))),
                content(listOf(expense("a", 10, name = "desktop"))),
            )
        assertEquals("phone", merged.expenses.single().name)
    }

    @Test
    fun `a paid mark never overrides an edit but both survive`() {
        val merged =
            assertMergesIdentically(
                // The phone changed the price at 20.
                content(listOf(expense("a", 20, price = 9f))),
                // The desktop marked a payment as paid at 30, with the old price and modified time.
                content(listOf(expense("a", 10, price = 5f, payments = mapOf(100L to 30L)))),
            )
        val result = merged.expenses.single()
        assertEquals(9f, result.price)
        assertEquals(listOf(at(100)), result.payments)
    }

    @Test
    fun `paid marks of both sides are combined`() {
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 10, payments = mapOf(100L to 11L)))),
                content(listOf(expense("a", 10, payments = mapOf(200L to 12L)))),
            )
        assertEquals(listOf(at(100), at(200)), merged.expenses.single().payments)
    }

    @Test
    fun `unmarking a payment wins over an older mark and is remembered`() {
        val key = paymentDeletionKey("a", at(100).toEpochMilliseconds())
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 10)), deletions = listOf(deletion(DeletionKind.PAYMENT, key, 50))),
                content(listOf(expense("a", 10, payments = mapOf(100L to 40L)))),
            )
        assertEquals(emptyList(), merged.expenses.single().payments)
        assertEquals(listOf(key), merged.sync!!.deletions.map { it.key })
    }

    @Test
    fun `marking a payment again after unmarking it brings it back`() {
        val key = paymentDeletionKey("a", at(100).toEpochMilliseconds())
        val merged =
            assertMergesIdentically(
                content(listOf(expense("a", 10)), deletions = listOf(deletion(DeletionKind.PAYMENT, key, 50))),
                content(listOf(expense("a", 10, payments = mapOf(100L to 60L)))),
            )
        assertEquals(listOf(at(100)), merged.expenses.single().payments)
        assertEquals(emptyList(), merged.sync!!.deletions)
    }

    @Test
    fun `a deleted expense stays deleted when the other side did not change it later`() {
        val merged =
            assertMergesIdentically(
                content(deletions = listOf(deletion(DeletionKind.EXPENSE, "a", 50))),
                content(listOf(expense("a", 40, payments = mapOf(100L to 45L)))),
            )
        assertEquals(emptyList(), merged.expenses)
        assertEquals(listOf("a"), merged.sync!!.deletions.map { it.key })
    }

    @Test
    fun `an unmarked payment stays unpaid when an edit brings the deleted expense back`() {
        val key = paymentDeletionKey("a", at(100).toEpochMilliseconds())
        val deleted =
            content(
                deletions =
                    listOf(
                        deletion(DeletionKind.PAYMENT, key, 50),
                        deletion(DeletionKind.EXPENSE, "a", 60),
                    ),
            )
        val edited = content(listOf(expense("a", 70, payments = mapOf(100L to 40L))))
        // The file may still have the expense or already know about the deletion only.
        listOf(content(listOf(expense("a", 10, payments = mapOf(100L to 40L)))), content()).forEach { file ->
            val synced = assertMergesIdentically(deleted, file)
            assertEquals(emptyList(), synced.expenses)
            val merged = assertMergesIdentically(synced, edited)
            assertEquals(emptyList(), merged.expenses.single().payments)
        }
    }

    @Test
    fun `an edit after the deletion brings the expense back`() {
        val merged =
            assertMergesIdentically(
                content(deletions = listOf(deletion(DeletionKind.EXPENSE, "a", 50))),
                content(listOf(expense("a", 60))),
            )
        assertEquals(listOf("a"), merged.expenses.map { it.uuid })
        assertEquals(emptyList(), merged.sync!!.deletions)
    }

    @Test
    fun `a paid mark after the deletion brings the expense back`() {
        val merged =
            assertMergesIdentically(
                content(deletions = listOf(deletion(DeletionKind.EXPENSE, "a", 50))),
                content(listOf(expense("a", 10, payments = mapOf(100L to 60L)))),
            )
        assertEquals(listOf("a"), merged.expenses.map { it.uuid })
    }

    @Test
    fun `a deleted tag is removed from expenses`() {
        val merged =
            assertMergesIdentically(
                content(deletions = listOf(deletion(DeletionKind.TAG, "t1", 50))),
                content(
                    listOf(expense("a", 10, tags = listOf("t1", "t2"))),
                    tags = listOf(tag("t1", 5), tag("t2", 5)),
                ),
            )
        assertEquals(listOf("t2"), merged.tags.map { it.uuid })
        assertEquals(listOf("t2"), merged.expenses.single().tagUuids)
    }

    @Test
    fun `the newest tag edit wins`() {
        val merged =
            assertMergesIdentically(
                content(tags = listOf(tag("t", 10, title = "old"))),
                content(tags = listOf(tag("t", 20, title = "new"))),
            )
        assertEquals("new", merged.tags.single().title)
    }

    @Test
    fun `settings are not synced`() {
        val backup = BackupContent(expenses = emptyList(), settings = BackupSettings(defaultCurrency = "USD"))
        assertEquals(BackupSettings(), SyncMerger.merge(content(), backup).settings)
    }

    @Test
    fun `a file without sync information can be merged`() {
        val plainBackup = BackupContent(expenses = listOf(expense("b", 5)))
        val merged = SyncMerger.merge(content(listOf(expense("a", 5))), plainBackup)
        assertEquals(listOf("a", "b"), merged.expenses.map { it.uuid })
        assertNull(plainBackup.sync)
    }

    @Test
    fun `overwrite makes the local data the truth for every device`() {
        val local =
            content(listOf(expense("a", 10, price = 1f, payments = mapOf(100L to 11L))), listOf(tag("t1", 5)))
        val remote =
            content(
                listOf(
                    expense("a", 500, price = 99f, payments = mapOf(100L to 400L, 200L to 450L)),
                    expense("b", 600),
                ),
                listOf(tag("t1", 400), tag("t2", 400)),
            )
        val result = SyncMerger.overwrite(local, remote, at(1000))
        assertEquals(listOf("a"), result.expenses.map { it.uuid })
        assertEquals(1f, result.expenses.single().price)
        assertEquals(listOf(at(100)), result.expenses.single().payments)
        assertEquals(listOf("t1"), result.tags.map { it.uuid })

        // Another device that still has the old data follows after merging with the result.
        val other = SyncMerger.merge(remote, result)
        assertEquals(result.comparable().expenses, other.comparable().expenses)
        assertEquals(result.comparable().tags, other.comparable().tags)
    }

    @Test
    fun `overwrite beats remote changes made in the future`() {
        val local = content(listOf(expense("a", 10)))
        val remote = content(listOf(expense("b", 5000)))
        val result = SyncMerger.overwrite(local, remote, at(1000))
        assertEquals(listOf("a"), result.expenses.map { it.uuid })
    }

    @Test
    fun `overwrite beats changes other devices make before the time this device already has`() {
        // The clock is behind what this device has, for example after an edit of a synced expense.
        val local = content(listOf(expense("a", 3000, price = 1f)))
        val result = SyncMerger.overwrite(local, content(listOf(expense("a", 100, price = 5f))), at(1000))
        val delayed = content(listOf(expense("a", 2000, price = 99f)))
        assertEquals(1f, assertMergesIdentically(result, delayed).expenses.single().price)
    }

    @Test
    fun `an expense that came back stays in any order after its payment is unmarked`() {
        val key = paymentDeletionKey("a", at(100).toEpochMilliseconds())
        val deleted = content(deletions = listOf(deletion(DeletionKind.EXPENSE, "a", 50)))
        val marked = content(listOf(expense("a", 10, payments = mapOf(100L to 60L))))
        val unmarked =
            content(listOf(expense("a", 10)), deletions = listOf(deletion(DeletionKind.PAYMENT, key, 70)))

        val first = assertMergesIdentically(assertMergesIdentically(deleted, marked), unmarked)
        val second = assertMergesIdentically(assertMergesIdentically(marked, unmarked), deleted)
        assertEquals(first.comparable(), second.comparable())
        assertEquals(emptyList(), first.expenses.single().payments)
    }

    @Test
    fun aReminderStoredForADismissedNotificationStays() {
        val plain = expense("a", modifiedAt = 1)
        val dismissed = plain.copy(reminders = listOf(BackupReminder(daysBefore = 3)))
        val merged = assertMergesIdentically(content(listOf(plain)), content(listOf(dismissed)))
        assertEquals(dismissed.reminders, merged.expenses.single().reminders)

        // Removing it by hand is a newer change.
        val removed = plain.copy(modifiedAt = at(2))
        val afterRemoval = assertMergesIdentically(content(listOf(removed)), content(listOf(dismissed)))
        assertEquals(emptyList(), afterRemoval.expenses.single().reminders)
    }
}
