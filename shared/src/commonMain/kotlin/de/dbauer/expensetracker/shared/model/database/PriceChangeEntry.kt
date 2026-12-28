package de.dbauer.expensetracker.shared.model.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "price_changes",
    foreignKeys = [
        ForeignKey(
            entity = RecurringExpenseEntry::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["expenseId", "startDate"], unique = true)],
)
data class PriceChangeEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "expenseId") val expenseId: Int,
    /** The first day with this price, as the start of that day in UTC in epoch milliseconds. */
    @ColumnInfo(name = "startDate") val startDate: Long,
    @ColumnInfo(name = "price") val price: Float,
)
