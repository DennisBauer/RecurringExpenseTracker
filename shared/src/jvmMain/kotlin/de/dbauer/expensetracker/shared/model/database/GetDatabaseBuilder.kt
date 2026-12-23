package de.dbauer.expensetracker.shared.model.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File

fun getDatabaseBuilder(): RoomDatabase.Builder<RecurringExpenseDatabase> {
    val dbFile =
        databaseFileIn(
            directory = appDataDirectory(),
            // Used by earlier versions. The system may empty it at any time.
            previousDirectory = File(System.getProperty("java.io.tmpdir")),
        )
    return Room
        .databaseBuilder<RecurringExpenseDatabase>(
            name = dbFile.absolutePath,
        ).setDriver(BundledSQLiteDriver())
}
