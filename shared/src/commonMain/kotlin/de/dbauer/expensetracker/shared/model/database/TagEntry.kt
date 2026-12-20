package de.dbauer.expensetracker.shared.model.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "tags",
    indices = [Index(value = ["uuid"], unique = true)],
)
data class TagEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "color") val color: Long,
    /** Identifies the tag across devices and backups, unlike the device-local [id]. */
    @ColumnInfo(name = "uuid") val uuid: String = newEntryUuid(),
    /** Epoch milliseconds of the last change made by the user. */
    @ColumnInfo(name = "modifiedAt") val modifiedAt: Long = 0,
)
