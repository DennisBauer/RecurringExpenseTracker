package de.dbauer.expensetracker.shared.model.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.datastore.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class RecurringExpenseDatabaseMigrationTest {
    private val uuidPattern = Regex("[0-9a-f]{32}")

    @Test
    fun openingVersion2DatabaseRunsAllMigrations() =
        runTest {
            val dbFile = File.createTempFile("migration-test", ".db").apply { delete() }

            // Create a database as Room 2 would have left it at schema version 2.
            val connection = BundledSQLiteDriver().open(dbFile.absolutePath)
            try {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recurring_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                        "NOT NULL, `name` TEXT, `description` TEXT, `price` REAL, `everyXRecurrence` INTEGER, " +
                        "`recurrence` INTEGER)",
                )
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
                )
                connection.execSQL(
                    "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                        "VALUES(42, '4f934843c2afcb230319f21e407a1b5f')",
                )
                connection.execSQL(
                    "INSERT INTO `recurring_expenses` (`name`, `description`, `price`, `everyXRecurrence`, " +
                        "`recurrence`) VALUES ('Netflix', 'Family plan', 9.99, 1, 3)",
                )
                connection.execSQL("PRAGMA user_version = 2")
            } finally {
                connection.close()
            }

            val database =
                RecurringExpenseDatabase.getRecurringExpenseDatabase(
                    Room
                        .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                        .setDriver(BundledSQLiteDriver()),
                )
            try {
                val expenses = database.recurringExpenseDao().getAllExpenses().first()
                assertEquals(1, expenses.size)
                assertEquals("Netflix", expenses.single().expense.name)
                // Migration 3->4 backfills color = 0, which migration 5->6 converts into a tag.
                assertEquals(
                    "Untitled",
                    expenses
                        .single()
                        .tags
                        .single()
                        .title,
                )
                assertTrue(
                    expenses
                        .single()
                        .expense.uuid
                        .matches(uuidPattern),
                )
                assertTrue(
                    expenses
                        .single()
                        .tags
                        .single()
                        .uuid
                        .matches(uuidPattern),
                )
            } finally {
                database.close()
                dbFile.delete()
            }
        }

    @Test
    fun migratingVersion11KeepsDataAndAssignsUniqueUuids() =
        runTest {
            val dbFile = File.createTempFile("migration-test", ".db").apply { delete() }
            createVersion11Database(dbFile)

            val database = openDatabase(dbFile)
            try {
                val dao = database.recurringExpenseDao()
                val expenses = dao.getAllExpenses().first()
                val tags = dao.getAllTags().first()

                assertEquals(listOf("Rent", "Gym", "Internet"), expenses.map { it.expense.name })
                assertEquals(listOf("Home", "Sport"), tags.map { it.title })
                val uuids = expenses.map { it.expense.uuid } + tags.map { it.uuid }
                assertTrue(uuids.all { it.matches(uuidPattern) })
                assertEquals(uuids.size, uuids.toSet().size)
                assertTrue(expenses.all { it.expense.modifiedAt > 0 } && tags.all { it.modifiedAt > 0 })

                val rent = expenses.first()
                assertEquals(listOf("Home"), rent.tags.map { it.title })
                assertEquals(listOf(3), rent.reminders.map { it.daysBeforePayment })
                val payments = dao.getPaymentRecordsForExpense(rent.expense.id)
                assertEquals(listOf(1_000L), payments.map { it.paymentDate })
                // Marks made before sync existed have no time, so they never beat a newer change.
                assertEquals(listOf(0L), payments.map { it.markedAt })
                assertTrue(dao.getDeletions().isEmpty())
                assertTrue(dao.getSafetyCopies().isEmpty())
                assertTrue(expenses.all { it.expense.price == 9.99f && it.priceChanges.isEmpty() })
            } finally {
                database.close()
                dbFile.delete()
            }
        }

    @Test
    fun onlyUserChangesUpdateModifiedAtAndUuidIsKept() =
        runTest {
            val dbFile = File.createTempFile("repository-test", ".db").apply { delete() }
            createVersion11Database(dbFile)

            val database = openDatabase(dbFile)
            try {
                val dao = database.recurringExpenseDao()
                val repository = ExpenseRepository(dao, FakeUserPreferencesRepository())
                val uuid = dao.getExpenseById(1)!!.expense.uuid

                suspend fun isModifiedBy(change: suspend () -> Unit): Boolean {
                    dao.setModifiedAt(1, 1)
                    change()
                    val entry = dao.getExpenseById(1)!!.expense
                    assertEquals(uuid, entry.uuid)
                    return entry.modifiedAt != 1L
                }

                val rent = repository.getRecurringExpenseById(1)!!
                assertTrue(isModifiedBy { repository.update(rent.copy(name = "New rent")) })
                // Paid marks are merged on their own when syncing, they don't change the expense.
                assertFalse(isModifiedBy { repository.markAsPaid(1, 2_000) })
                assertTrue(dao.getPaymentRecord(1, 2_000)!!.markedAt > 0)
                assertFalse(isModifiedBy { repository.markAsUnpaid(1, 2_000) })
                assertEquals(
                    listOf(DeletionKind.PAYMENT to paymentDeletionKey(uuid, 2_000)),
                    dao.getDeletions().map { it.kind to it.entryKey },
                )
                repository.markAsPaid(1, 2_000)
                assertTrue(dao.getDeletions().isEmpty())
                assertTrue(isModifiedBy { repository.archive(1, 5_000) })
                assertTrue(isModifiedBy { repository.unarchive(1) })
                assertFalse(
                    isModifiedBy {
                        val shownAt = Instant.fromEpochMilliseconds(9)
                        repository.updateNotificationState(
                            1,
                            rent.reminders.map { it.copy(lastNotificationDate = shownAt) },
                        )
                    },
                )
                assertEquals(9, dao.getRemindersForExpense(1).single().lastNotificationDate)
                val ending = rent.copy(endDate = Instant.parse("2026-03-10T00:00:00Z"))
                repository.update(ending)
                // Backups can contain expenses without a name.
                repository.insert(ending.copy(id = 0, name = "", tags = emptyList(), reminders = emptyList()))
                val lastDay = Instant.parse("2026-03-10T23:59:00Z")
                assertTrue(repository.autoArchiveExpired(lastDay, TimeZone.UTC).isEmpty())
                assertFalse(isModifiedBy { repository.clearEndDateIfOverdue(1, lastDay, TimeZone.UTC) })
                val dayAfter = Instant.parse("2026-03-11T00:00:00Z")
                assertFalse(
                    isModifiedBy {
                        assertEquals(
                            setOf(rent.name, ""),
                            repository.autoArchiveExpired(dayAfter, TimeZone.UTC).map { it.name }.toSet(),
                        )
                    },
                )
                assertTrue(repository.autoArchiveExpired(dayAfter, TimeZone.UTC).isEmpty())
                assertEquals(dayAfter.toEpochMilliseconds(), dao.getExpenseById(1)!!.expense.archivedDate)

                val tag = dao.getTagById(1)
                repository.update(Tag(title = "House", color = 7, id = 1))
                val updatedTag = dao.getTagById(1)
                assertEquals("House" to 7L, updatedTag.title to updatedTag.color)
                assertEquals(tag.uuid, updatedTag.uuid)

                repository.delete(Tag(title = "House", color = 7, id = 1))
                repository.delete(repository.getRecurringExpenseById(1)!!)
                assertEquals(
                    setOf(DeletionKind.TAG to tag.uuid, DeletionKind.EXPENSE to uuid),
                    dao.getDeletions().map { it.kind to it.entryKey }.toSet(),
                )
            } finally {
                database.close()
                dbFile.delete()
            }
        }

    private fun openDatabase(dbFile: File): RecurringExpenseDatabase =
        RecurringExpenseDatabase.getRecurringExpenseDatabase(
            Room
                .databaseBuilder<RecurringExpenseDatabase>(name = dbFile.absolutePath)
                .setDriver(BundledSQLiteDriver()),
        )

    /** Uses the exported schema of version 11, so it matches what released app versions created. */
    private fun createVersion11Database(dbFile: File) {
        val schema =
            Json
                .parseToJsonElement(
                    File("schemas/${RecurringExpenseDatabase::class.qualifiedName}/11.json").readText(),
                ).jsonObject
                .getValue("database")
                .jsonObject
        val connection = BundledSQLiteDriver().open(dbFile.absolutePath)
        try {
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                val table = entity.getValue("tableName").jsonPrimitive.content
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(entity) + indices).forEach {
                    connection.execSQL(
                        it
                            .getValue("createSql")
                            .jsonPrimitive.content
                            .replace("\${TABLE_NAME}", table),
                    )
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
            listOf("Rent", "Gym", "Internet").forEach { name ->
                connection.execSQL(
                    "INSERT INTO recurring_expenses (name, description, price, everyXRecurrence, recurrence, " +
                        "currencyCode, notifyForExpense, requireManualConfirmation) " +
                        "VALUES ('$name', '', 9.99, 1, 3, '', 1, 0)",
                )
            }
            connection.execSQL("INSERT INTO tags (title, color) VALUES ('Home', 1), ('Sport', 2)")
            connection.execSQL("INSERT INTO ExpenseTagCrossRef (expenseId, tagId) VALUES (1, 1), (2, 2)")
            connection.execSQL("INSERT INTO reminders (expenseId, daysBeforePayment) VALUES (1, 3)")
            connection.execSQL("INSERT INTO payment_records (expenseId, paymentDate) VALUES (1, 1000)")
            connection.execSQL("PRAGMA user_version = 11")
        } finally {
            connection.close()
        }
    }
}
