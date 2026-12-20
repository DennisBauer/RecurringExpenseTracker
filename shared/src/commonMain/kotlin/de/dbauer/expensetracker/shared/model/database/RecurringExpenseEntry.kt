package de.dbauer.expensetracker.shared.model.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "recurring_expenses",
    indices = [Index(value = ["uuid"], unique = true)],
)
data class RecurringExpenseEntry(
    @PrimaryKey(autoGenerate = true) val id: Int,
    @ColumnInfo(name = "name") val name: String?,
    @ColumnInfo(name = "description") val description: String?,
    @ColumnInfo(name = "price") val price: Float?,
    @ColumnInfo(name = "everyXRecurrence") val everyXRecurrence: Int?,
    @ColumnInfo(name = "recurrence") val recurrence: Int?,
    @ColumnInfo(name = "firstPayment") val firstPayment: Long?,
    @ColumnInfo(name = "currencyCode") val currencyCode: String,
    @ColumnInfo(name = "notifyForExpense") val notifyForExpense: Boolean,
    @ColumnInfo(name = "requireManualConfirmation") val requireManualConfirmation: Boolean = false,
    @ColumnInfo(name = "endDate") val endDate: Long? = null,
    @ColumnInfo(name = "archivedDate") val archivedDate: Long? = null,
    /** Identifies the expense across devices and backups, unlike the device-local [id]. */
    @ColumnInfo(name = "uuid") val uuid: String = newEntryUuid(),
    /** Epoch milliseconds of the last change made by the user. */
    @ColumnInfo(name = "modifiedAt") val modifiedAt: Long = 0,
) {
    /** The interval is at least 1. Older app versions allowed to enter 0. */
    fun getInterval(): Int = (everyXRecurrence ?: 1).coerceAtLeast(1)

    fun getMonthlyPrice(): Float {
        return when (recurrence) {
            RecurrenceDatabase.Daily.value -> {
                (365 / 12f) / getInterval() * price!!
            }

            RecurrenceDatabase.Weekly.value -> {
                (52 / 12f) / getInterval() * price!!
            }

            RecurrenceDatabase.Monthly.value -> {
                1f / getInterval() * price!!
            }

            RecurrenceDatabase.Yearly.value -> {
                price!! / (getInterval() * 12f)
            }

            else -> {
                0f
            }
        }
    }
}

internal enum class RecurrenceDatabase(
    val value: Int,
) {
    Daily(1),
    Weekly(2),
    Monthly(3),
    Yearly(4),
}
