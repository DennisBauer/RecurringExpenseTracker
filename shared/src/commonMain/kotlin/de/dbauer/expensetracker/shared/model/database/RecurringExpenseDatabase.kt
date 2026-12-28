package de.dbauer.expensetracker.shared.model.database

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL
import de.dbauer.expensetracker.shared.ioDispatcher

// The Room compiler generates the `actual` implementations.
@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object RecurringExpenseDatabaseConstructor : RoomDatabaseConstructor<RecurringExpenseDatabase> {
    override fun initialize(): RecurringExpenseDatabase
}

@Database(
    entities = [
        RecurringExpenseEntry::class,
        TagEntry::class,
        ExpenseTagCrossRefEntry::class,
        ReminderEntry::class,
        PaymentRecordEntry::class,
        DeletionEntry::class,
        SafetyCopyEntry::class,
        PriceChangeEntry::class,
    ],
    version = RecurringExpenseDatabase.VERSION,
)
@ConstructedBy(RecurringExpenseDatabaseConstructor::class)
abstract class RecurringExpenseDatabase : RoomDatabase() {
    abstract fun recurringExpenseDao(): RecurringExpenseDao

    companion object {
        const val VERSION = 14

        fun getRecurringExpenseDatabase(builder: Builder<RecurringExpenseDatabase>): RecurringExpenseDatabase {
            return builder
                .addMigrations(migration_1_2)
                .addMigrations(migration_2_3)
                .addMigrations(migration_3_4)
                .addMigrations(migration_4_5)
                .addMigrations(migration_5_6)
                .addMigrations(migration_6_7)
                .addMigrations(migration_7_8)
                .addMigrations(migration_8_9)
                .addMigrations(migration_9_10)
                .addMigrations(migration_10_11)
                .addMigrations(migration_11_12)
                .addMigrations(migration_12_13)
                .addMigrations(migration_13_14)
                .fallbackToDestructiveMigrationOnDowngrade(true)
                .setQueryCoroutineContext(ioDispatcher)
                .build()
        }

        private val migration_1_2 =
            object : Migration(1, 2) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN everyXRecurrence INTEGER DEFAULT 1",
                    )
                    connection.executeSQL("ALTER TABLE recurring_expenses ADD COLUMN recurrence INTEGER DEFAULT 3")
                }
            }

        private val migration_2_3 =
            object : Migration(2, 3) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN firstPayment INTEGER DEFAULT 0",
                    )
                }
            }

        private val migration_3_4 =
            object : Migration(3, 4) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL("ALTER TABLE recurring_expenses ADD COLUMN color INTEGER DEFAULT 0")
                }
            }

        private val migration_4_5 =
            object : Migration(4, 5) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "UPDATE recurring_expenses SET firstPayment = NULL WHERE firstPayment = 0",
                    )
                }
            }

        private val migration_5_6 =
            object : Migration(5, 6) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN currencyCode TEXT DEFAULT '' NOT NULL",
                    )
                }
            }

        private val migration_6_7 =
            object : Migration(6, 7) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN notifyForExpense INTEGER NOT NULL DEFAULT 1",
                    )
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN notifyXDaysBefore INTEGER DEFAULT null",
                    )
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN lastNotificationDate INTEGER DEFAULT 0",
                    )
                }
            }
        val migration_7_8 =
            object : Migration(7, 8) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    // 1) Create new tables required by v8
                    connection.executeSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tags` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `color` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )

                    connection.executeSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `ExpenseTagCrossRef` (
                            `expenseId` INTEGER NOT NULL,
                            `tagId` INTEGER NOT NULL,
                            PRIMARY KEY(`expenseId`, `tagId`)
                        )
                        """.trimIndent(),
                    )

                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_ExpenseTagCrossRef_tagId` ON `ExpenseTagCrossRef` (`tagId`)",
                    )
                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_ExpenseTagCrossRef_expenseId` ON `ExpenseTagCrossRef` (`expenseId`)",
                    )

                    // ----------------------------------------------------------
                    // 2) Map enum IDs (recurring_expenses.color) -> ARGB integer
                    //    and create one tag per distinct enum id present in DB.
                    // ----------------------------------------------------------
                    //
                    // Mapping used (light-theme hex -> decimal):
                    //   2 (Red)      -> 0x80990000  = 2157510656
                    //   3 (Orange)   -> 0x80994d00  = 2157530368
                    //   4 (Yellow)   -> 0x80999900  = 2157549824
                    //   5 (Green)    -> 0x80009900  = 2147522816
                    //   6 (Mint)     -> 0x8000994d  = 2147522893
                    //   7 (Turquoise)-> 0x80009999  = 2147522969
                    //   8 (Cyan)     -> 0x80004c99  = 2147503257
                    //   9 (Blue)     -> 0x80000099  = 2147483801
                    //  10 (Purple)   -> 0x804c0099  = 2152464537
                    //  11 (Pink)     -> 0x80990099  = 2157510809
                    //  12 (Maroon)   -> 0x8099004d  = 2157510733

                    connection.executeSQL(
                        """
                        INSERT INTO tags (title, color)
                        SELECT 'Untitled',
                          CASE color
                            WHEN 2 THEN 2157510656
                            WHEN 3 THEN 2157530368
                            WHEN 4 THEN 2157549824
                            WHEN 5 THEN 2147522816
                            WHEN 6 THEN 2147522893
                            WHEN 7 THEN 2147522969
                            WHEN 8 THEN 2147503257
                            WHEN 9 THEN 2147483801
                            WHEN 10 THEN 2152464537
                            WHEN 11 THEN 2157510809
                            WHEN 12 THEN 2157510733
                            ELSE 0
                          END
                        FROM (
                          SELECT DISTINCT color
                          FROM recurring_expenses
                          WHERE color IS NOT NULL AND color != 1
                        )
                        """.trimIndent(),
                    )

                    // ----------------------------------------------------------
                    // 3) Create crossrefs: for each expense link to the tag that
                    //    contains the mapped color value for that expense's enum id.
                    // ----------------------------------------------------------
                    connection.executeSQL(
                        """
                        INSERT OR IGNORE INTO ExpenseTagCrossRef (expenseId, tagId)
                        SELECT r.id AS expenseId, t.id AS tagId
                        FROM recurring_expenses r
                        JOIN tags t ON t.color =
                          (CASE r.color
                            WHEN 2 THEN 2157510656
                            WHEN 3 THEN 2157530368
                            WHEN 4 THEN 2157549824
                            WHEN 5 THEN 2147522816
                            WHEN 6 THEN 2147522893
                            WHEN 7 THEN 2147522969
                            WHEN 8 THEN 2147503257
                            WHEN 9 THEN 2147483801
                            WHEN 10 THEN 2152464537
                            WHEN 11 THEN 2157510809
                            WHEN 12 THEN 2157510733
                            ELSE 0
                          END)
                        WHERE r.color IS NOT NULL AND r.color != 1
                        """.trimIndent(),
                    )

                    // ----------------------------------------------------------
                    // 4) Remove old 'color' column from recurring_expenses
                    //    (recreate table without the column and copy data).
                    // ----------------------------------------------------------
                    connection.executeSQL("PRAGMA foreign_keys=OFF")

                    connection.executeSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `recurring_expenses_new` (
                          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                          `name` TEXT,
                          `description` TEXT,
                          `price` REAL,
                          `everyXRecurrence` INTEGER,
                          `recurrence` INTEGER,
                          `firstPayment` INTEGER,
                          `currencyCode` TEXT NOT NULL,
                          `notifyForExpense` INTEGER NOT NULL,
                          `notifyXDaysBefore` INTEGER,
                          `lastNotificationDate` INTEGER
                        )
                        """.trimIndent(),
                    )

                    connection.executeSQL(
                        """
                        INSERT INTO recurring_expenses_new
                        (id, name, description, price, everyXRecurrence, recurrence, firstPayment, currencyCode, notifyForExpense, notifyXDaysBefore, lastNotificationDate)
                        SELECT id, name, description, price, everyXRecurrence, recurrence, firstPayment, currencyCode, notifyForExpense, notifyXDaysBefore, lastNotificationDate
                        FROM recurring_expenses
                        """.trimIndent(),
                    )

                    connection.executeSQL("DROP TABLE IF EXISTS recurring_expenses")
                    connection.executeSQL("ALTER TABLE recurring_expenses_new RENAME TO recurring_expenses")

                    connection.executeSQL("PRAGMA foreign_keys=ON")
                }
            }
        val migration_8_9 =
            object : Migration(8, 9) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    // 1) Create reminders table
                    connection.executeSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `reminders` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `expenseId` INTEGER NOT NULL,
                            `daysBeforePayment` INTEGER NOT NULL,
                            `lastNotificationDate` INTEGER,
                            FOREIGN KEY(`expenseId`) REFERENCES `recurring_expenses`(`id`) ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )

                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_reminders_expenseId` ON `reminders` (`expenseId`)",
                    )

                    // 2) Migrate existing notifyXDaysBefore values to the reminders table
                    connection.executeSQL(
                        """
                        INSERT INTO reminders (expenseId, daysBeforePayment, lastNotificationDate)
                        SELECT id, notifyXDaysBefore, lastNotificationDate
                        FROM recurring_expenses
                        WHERE notifyXDaysBefore IS NOT NULL
                        """.trimIndent(),
                    )

                    // 3) Remove old notification columns from recurring_expenses
                    connection.executeSQL("PRAGMA foreign_keys=OFF")

                    connection.executeSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `recurring_expenses_new` (
                          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                          `name` TEXT,
                          `description` TEXT,
                          `price` REAL,
                          `everyXRecurrence` INTEGER,
                          `recurrence` INTEGER,
                          `firstPayment` INTEGER,
                          `currencyCode` TEXT NOT NULL,
                          `notifyForExpense` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )

                    connection.executeSQL(
                        """
                        INSERT INTO recurring_expenses_new
                        (id, name, description, price, everyXRecurrence, recurrence, firstPayment, currencyCode, notifyForExpense)
                        SELECT id, name, description, price, everyXRecurrence, recurrence, firstPayment, currencyCode, notifyForExpense
                        FROM recurring_expenses
                        """.trimIndent(),
                    )

                    connection.executeSQL("DROP TABLE IF EXISTS recurring_expenses")
                    connection.executeSQL("ALTER TABLE recurring_expenses_new RENAME TO recurring_expenses")

                    connection.executeSQL("PRAGMA foreign_keys=ON")
                }
            }
        val migration_9_10 =
            object : Migration(9, 10) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN requireManualConfirmation INTEGER NOT NULL DEFAULT 0",
                    )
                    connection.executeSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `payment_records` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `expenseId` INTEGER NOT NULL,
                            `paymentDate` INTEGER NOT NULL,
                            FOREIGN KEY(`expenseId`) REFERENCES `recurring_expenses`(`id`) ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_payment_records_expenseId` ON `payment_records` (`expenseId`)",
                    )
                }
            }
        val migration_10_11 =
            object : Migration(10, 11) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN endDate INTEGER DEFAULT NULL",
                    )
                    connection.executeSQL(
                        "ALTER TABLE recurring_expenses ADD COLUMN archivedDate INTEGER DEFAULT NULL",
                    )
                }
            }
        val migration_11_12 =
            object : Migration(11, 12) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    listOf("recurring_expenses", "tags").forEach { table ->
                        connection.executeSQL("ALTER TABLE $table ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
                        connection.executeSQL(
                            "ALTER TABLE $table ADD COLUMN modifiedAt INTEGER NOT NULL DEFAULT 0",
                        )
                        // randomblob() is evaluated for every row, so each one gets its own id.
                        connection.executeSQL(
                            "UPDATE $table SET uuid = lower(hex(randomblob(16))), " +
                                "modifiedAt = CAST(strftime('%s', 'now') AS INTEGER) * 1000",
                        )
                        connection.executeSQL(
                            "CREATE UNIQUE INDEX IF NOT EXISTS `index_${table}_uuid` ON `$table` (`uuid`)",
                        )
                    }
                }
            }
        val migration_12_13 =
            object : Migration(12, 13) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "ALTER TABLE payment_records ADD COLUMN markedAt INTEGER NOT NULL DEFAULT 0",
                    )
                    connection.executeSQL(
                        "CREATE TABLE IF NOT EXISTS `sync_deletions` (`kind` TEXT NOT NULL, " +
                            "`entryKey` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`kind`, `entryKey`))",
                    )
                    connection.executeSQL(
                        "CREATE TABLE IF NOT EXISTS `sync_safety_copies` (`id` INTEGER PRIMARY KEY " +
                            "AUTOINCREMENT NOT NULL, `createdAt` INTEGER NOT NULL, `content` TEXT NOT NULL, " +
                            "`reason` TEXT NOT NULL, `expenseCount` INTEGER NOT NULL)",
                    )
                }
            }
        val migration_13_14 =
            object : Migration(13, 14) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL(
                        "CREATE TABLE IF NOT EXISTS `price_changes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                            "NOT NULL, `expenseId` INTEGER NOT NULL, `startDate` INTEGER NOT NULL, " +
                            "`price` REAL NOT NULL, FOREIGN KEY(`expenseId`) REFERENCES " +
                            "`recurring_expenses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                    )
                    connection.executeSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_price_changes_expenseId_startDate` " +
                            "ON `price_changes` (`expenseId`, `startDate`)",
                    )
                }
            }
    }
}
