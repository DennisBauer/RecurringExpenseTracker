package de.dbauer.expensetracker.shared.model.database

import Constants
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val APP_DIRECTORY = "de.dbauer.expensetracker"

/** Where the operating system wants apps to keep their data. */
internal fun appDataDirectory(
    osName: String = System.getProperty("os.name"),
    home: String = System.getProperty("user.home"),
    environment: (String) -> String? = System::getenv,
): File {
    val parent =
        when {
            osName.startsWith("Windows", ignoreCase = true) -> {
                environment("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
            }

            osName.startsWith("Mac", ignoreCase = true) -> {
                File(home, "Library/Application Support")
            }

            else -> {
                // Relative paths have to be ignored according to the specification.
                environment("XDG_DATA_HOME")?.let(::File)?.takeIf { it.isAbsolute } ?: File(home, ".local/share")
            }
        }
    return File(parent, APP_DIRECTORY)
}

/**
 * The database file in [directory]. A database in [previousDirectory] is moved there first. If that
 * fails, the database stays in [previousDirectory], so that the user never starts without their data.
 */
internal fun databaseFileIn(
    directory: File,
    previousDirectory: File,
): File {
    val file = File(directory, Constants.DATABASE_NAME)
    val previous = File(previousDirectory, Constants.DATABASE_NAME)
    try {
        Files.createDirectories(directory.toPath())
        if (file.exists() || !previous.exists()) return file

        // The latest changes may only be in the log. The database comes last, because the move
        // counts as done once it exists.
        val log = previous.withSuffix("-wal")
        if (log.exists()) {
            copy(log, file.withSuffix("-wal"))
        } else {
            Files.deleteIfExists(file.withSuffix("-wal").toPath())
        }
        val temporary = file.withSuffix(".tmp")
        copy(previous, temporary)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    } catch (e: IOException) {
        e.printStackTrace()
        // Without a previous database, using its directory would hide the data in [directory] behind an
        // empty database. Opening the unavailable file fails instead.
        return if (previous.exists()) previous else file
    }
    listOf("", "-wal", "-shm", ".lck").forEach { previous.withSuffix(it).delete() }
    return file
}

private fun File.withSuffix(suffix: String) = File(parentFile, name + suffix)

private fun copy(
    from: File,
    to: File,
) {
    Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
}
