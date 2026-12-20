package de.dbauer.expensetracker.shared.model.backup

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import kotlinx.coroutines.CancellationException
import kotlin.time.Instant

/**
 * Reads the expenses of a database file taken from an old backup. The file is migrated to the
 * current version while doing so, therefore [path] must be a temporary copy.
 */
internal suspend fun readLegacyDatabase(
    path: String,
    driver: SQLiteDriver,
    builder: RoomDatabase.Builder<RecurringExpenseDatabase>,
    defaultCurrencyCode: String,
    createdAt: Instant?,
): LegacyBackup =
    try {
        // Room would silently delete the data of a newer version.
        when (readUserVersion(driver, path)) {
            in 1L..RecurringExpenseDatabase.VERSION.toLong() -> {
                val database = RecurringExpenseDatabase.getRecurringExpenseDatabase(builder)
                try {
                    val snapshot = database.recurringExpenseDao().getBackupSnapshot()
                    LegacyBackup.Content(
                        BackupContent(
                            createdAt = createdAt,
                            expenses = snapshot.toBackupExpenses(defaultCurrencyCode),
                            tags = snapshot.toBackupTags(),
                        ),
                    )
                } finally {
                    database.close()
                }
            }

            0L -> {
                LegacyBackup.Invalid
            }

            else -> {
                LegacyBackup.TooNew
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        LegacyBackup.Invalid
    }

private suspend fun readUserVersion(
    driver: SQLiteDriver,
    path: String,
): Long {
    val connection = driver.open(path)
    try {
        val statement = connection.prepare("PRAGMA user_version")
        try {
            statement.step()
            return statement.getLong(0)
        } finally {
            statement.close()
        }
    } finally {
        connection.close()
    }
}
