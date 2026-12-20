package de.dbauer.expensetracker.shared.model.backup

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class LegacyDatabaseReaderTest {
    private val directory =
        File.createTempFile("legacy", "").apply {
            delete()
            mkdirs()
        }
    private val dbFile = File(directory, "recurring-expenses")

    @AfterTest
    fun tearDown() {
        directory.deleteRecursively()
    }

    private suspend fun read() =
        readLegacyDatabase(
            path = dbFile.absolutePath,
            driver = BundledSQLiteDriver(),
            builder =
                Room
                    .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                    .setDriver(BundledSQLiteDriver()),
            defaultCurrencyCode = "EUR",
            createdAt = Instant.fromEpochSeconds(1),
        )

    private fun createDatabase(version: Int) {
        val connection = BundledSQLiteDriver().open(dbFile.absolutePath)
        try {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                    "NOT NULL, `name` TEXT, `description` TEXT, `price` REAL, `everyXRecurrence` INTEGER, " +
                    "`recurrence` INTEGER)",
            )
            connection.execSQL(
                "INSERT INTO `recurring_expenses` (`name`, `description`, `price`, `everyXRecurrence`, " +
                    "`recurrence`) VALUES ('Netflix', 'Family plan', 9.99, 1, 4)",
            )
            connection.execSQL("PRAGMA user_version = $version")
        } finally {
            connection.close()
        }
    }

    @Test
    fun readsAndMigratesOldDatabase() =
        runTest {
            createDatabase(version = 2)
            val content = assertIs<LegacyBackup.Content>(read()).content
            val expense = content.expenses.single()
            assertEquals("Netflix", expense.name)
            assertEquals(9.99f, expense.price)
            assertEquals("yearly", expense.recurrence)
            // Old databases leave the currency empty for the default one.
            assertEquals("EUR", expense.currency)
            assertEquals(Instant.fromEpochSeconds(1), content.createdAt)
            assertTrue(content.isValid())
        }

    @Test
    fun newerDatabaseIsNotOpened() =
        runTest {
            createDatabase(version = RecurringExpenseDatabase.VERSION + 1)
            assertEquals(LegacyBackup.TooNew, read())
        }

    @Test
    fun otherFilesAreInvalid() =
        runTest {
            dbFile.writeText("This is not a database. ".repeat(100))
            assertEquals(LegacyBackup.Invalid, read())
            dbFile.writeBytes(ByteArray(0))
            assertEquals(LegacyBackup.Invalid, read())
        }
}
