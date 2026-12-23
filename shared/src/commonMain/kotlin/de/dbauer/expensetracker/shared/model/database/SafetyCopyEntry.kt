package de.dbauer.expensetracker.shared.model.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * The data as it was before sync applied changes from another device. Stored as the text of a
 * backup file, which is not encrypted, like the rest of the database.
 */
@Entity(tableName = "sync_safety_copies")
data class SafetyCopyEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "createdAt") val createdAt: Long,
    @ColumnInfo(name = "content") val content: String,
    /** One of the values of [SafetyCopyReason]. */
    @ColumnInfo(name = "reason") val reason: String = SafetyCopyReason.CHANGES,
    @ColumnInfo(name = "expenseCount") val expenseCount: Int = 0,
)

/** What happened right after the copy was made. */
object SafetyCopyReason {
    /** Ordinary changes of another device. */
    const val CHANGES = "changes"
    const val JOIN = "join"
    const val REMOVAL = "removal"
    const val RESTORE = "restore"
}
