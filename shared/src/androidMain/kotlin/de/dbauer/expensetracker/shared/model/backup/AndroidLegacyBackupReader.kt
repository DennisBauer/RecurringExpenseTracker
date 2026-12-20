package de.dbauer.expensetracker.shared.model.backup

import Constants
import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import de.dbauer.expensetracker.shared.forEachEntry
import de.dbauer.expensetracker.shared.getDefaultCurrencyCode
import de.dbauer.expensetracker.shared.ioDispatcher
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDatabase
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.time.Instant

class AndroidLegacyBackupReader(
    private val context: Context,
    private val userPreferencesRepository: IUserPreferencesRepository,
) : LegacyBackupReader {
    override suspend fun read(bytes: ByteArray): LegacyBackup =
        withContext(ioDispatcher) {
            val directory = File(context.cacheDir, "legacy-backup-${UUID.randomUUID()}")
            try {
                directory.mkdirs()
                val createdAt = extractDatabase(bytes, directory)
                val databaseFile = File(directory, Constants.DATABASE_NAME)
                if (!databaseFile.exists()) return@withContext LegacyBackup.Invalid
                readLegacyDatabase(
                    path = databaseFile.absolutePath,
                    driver = AndroidSQLiteDriver(),
                    builder =
                        Room
                            .databaseBuilder<RecurringExpenseDatabase>(
                                context = context,
                                name = databaseFile.absolutePath,
                            ).setDriver(AndroidSQLiteDriver()),
                    defaultCurrencyCode =
                        userPreferencesRepository.defaultCurrency.get().getDefaultCurrencyCode(),
                    createdAt = createdAt,
                )
            } catch (_: IOException) {
                LegacyBackup.Invalid
            } finally {
                directory.deleteRecursively()
            }
        }

    /**
     * Extracts only files with a known name, the database and its write-ahead log, so entries can't
     * be written outside of [directory]. SQLite recreates the third file, the index of the log.
     */
    private fun extractDatabase(
        bytes: ByteArray,
        directory: File,
    ): Instant? {
        val fileNames = listOf(Constants.DATABASE_NAME, "${Constants.DATABASE_NAME}-wal")
        var createdAt: Instant? = null
        ZipInputStream(bytes.inputStream()).use { zip ->
            zip.forEachEntry { entry ->
                val fileName = fileNames.firstOrNull { it == entry.name } ?: return@forEachEntry
                File(directory, fileName).outputStream().use { zip.copyTo(it) }
                if (entry.time > 0) createdAt = Instant.fromEpochMilliseconds(entry.time)
            }
        }
        return createdAt
    }
}
