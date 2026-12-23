package de.dbauer.expensetracker.shared.model.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity

/**
 * Remembers that something was deleted, so that syncing doesn't bring it back from another device.
 * Only the sync file looks at this. Backups don't contain it.
 */
@Entity(tableName = "sync_deletions", primaryKeys = ["kind", "entryKey"])
data class DeletionEntry(
    @ColumnInfo(name = "kind") val kind: String,
    /** The uuid of an expense or tag, or [paymentDeletionKey] for a paid mark. */
    @ColumnInfo(name = "entryKey") val entryKey: String,
    /** Epoch milliseconds. */
    @ColumnInfo(name = "deletedAt") val deletedAt: Long,
)

/** The values of [DeletionEntry.kind]. They are part of the sync file format. */
object DeletionKind {
    const val EXPENSE = "expense"
    const val TAG = "tag"
    const val PAYMENT = "payment"
}

fun paymentDeletionKey(
    expenseUuid: String,
    paymentDateEpoch: Long,
): String = "$expenseUuid|$paymentDateEpoch"
