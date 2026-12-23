package de.dbauer.expensetracker.shared.model.database

import Constants
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DatabaseLocationTest {
    private val root = Files.createTempDirectory("database-location").toFile()
    private val old = File(root, "tmp").apply { mkdirs() }
    private val new = File(root, "data/app")

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun open(file: File) =
        RecurringExpenseDatabase.getRecurringExpenseDatabase(
            Room
                .databaseBuilder<RecurringExpenseDatabase>(name = file.absolutePath)
                .setDriver(BundledSQLiteDriver()),
        )

    private suspend fun addTag(
        file: File,
        title: String,
    ) {
        val database = open(file)
        database.recurringExpenseDao().insert(TagEntry(title = title, color = 1))
        database.close()
    }

    private suspend fun tagsIn(file: File): List<String> {
        val database = open(file)
        return database
            .recurringExpenseDao()
            .getTags()
            .map { it.title }
            .also { database.close() }
    }

    @Test
    fun aNewInstallationStartsInTheDataDirectory() =
        runTest {
            val file = databaseFileIn(new, old)
            assertEquals(File(new, Constants.DATABASE_NAME), file)
            addTag(file, "Home")
            assertEquals(listOf("Home"), tagsIn(databaseFileIn(new, old)))
        }

    @Test
    fun existingDataIsMoved() =
        runTest {
            addTag(File(old, Constants.DATABASE_NAME), "Home")
            assertEquals(listOf("Home"), tagsIn(databaseFileIn(new, old)))
            assertEquals(emptyList(), old.list()?.toList())
        }

    @Test
    fun changesThatAreOnlyInTheLogAreMovedAsWell() =
        runTest {
            // Copied while it is open, like after a crash.
            val live = File(root, "live").apply { mkdirs() }
            val database = open(File(live, Constants.DATABASE_NAME))
            database.recurringExpenseDao().insert(TagEntry(title = "Home", color = 1))
            assertTrue(File(live, "${Constants.DATABASE_NAME}-wal").length() > 0)
            live.copyRecursively(old, overwrite = true)
            database.close()

            assertEquals(listOf("Home"), tagsIn(databaseFileIn(new, old)))
        }

    @Test
    fun anExistingDatabaseIsNeverReplaced() =
        runTest {
            addTag(databaseFileIn(new, old), "Current")
            addTag(File(old, Constants.DATABASE_NAME), "Old")
            assertEquals(listOf("Current"), tagsIn(databaseFileIn(new, old)))
            assertTrue(File(old, Constants.DATABASE_NAME).exists())
        }

    @Test
    fun theOldDatabaseIsUsedIfItCannotBeMoved() =
        runTest {
            val previous = File(old, Constants.DATABASE_NAME)
            addTag(previous, "Home")
            // A directory with content can't be replaced by the copy.
            File(new, "${Constants.DATABASE_NAME}.tmp/blocked").mkdirs()
            val file = databaseFileIn(new, old)
            assertEquals(previous, file)
            assertEquals(listOf("Home"), tagsIn(file))
        }

    @Test
    fun theOldDatabaseIsUsedIfTheNewDirectoryCannotBeCreated() =
        runTest {
            val previous = File(old, Constants.DATABASE_NAME)
            addTag(previous, "Home")
            new.parentFile.writeText("not a directory")
            assertEquals(previous, databaseFileIn(new, old))
        }

    @Test
    fun aMovedDatabaseIsNotReplacedWithAnEmptyOneInTheOldDirectory() {
        // Like a data directory that is not available at the moment.
        new.parentFile.writeText("not a directory")
        assertEquals(File(new, Constants.DATABASE_NAME), databaseFileIn(new, old))
    }

    @Test
    fun usesTheDataDirectoryOfTheSystem() {
        val none: (String) -> String? = { null }
        val app = "de.dbauer.expensetracker"
        assertEquals(File("/home/me/.local/share/$app"), appDataDirectory("Linux", "/home/me", none))
        // Not a fixed path, because what is absolute depends on the system the test runs on.
        val absolute = root.absolutePath
        assertEquals(File(absolute, app), appDataDirectory("Linux", "/home/me") { absolute })
        assertEquals(File("/home/me/.local/share/$app"), appDataDirectory("Linux", "/home/me") { "data" })
        assertEquals(
            File("/Users/me/Library/Application Support/$app"),
            appDataDirectory("Mac OS X", "/Users/me", none),
        )
        assertEquals(File("/roaming/$app"), appDataDirectory("Windows 11", "/me") { "/roaming" })
        assertEquals(File("/me/AppData/Roaming/$app"), appDataDirectory("Windows 11", "/me", none))
    }
}
