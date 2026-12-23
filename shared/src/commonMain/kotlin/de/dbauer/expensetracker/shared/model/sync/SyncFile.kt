package de.dbauer.expensetracker.shared.model.sync

import de.dbauer.expensetracker.shared.model.backup.MAX_BACKUP_SIZE
import io.github.vinceglb.filekit.PlatformFile

enum class SyncError {
    /** The file was deleted or moved. */
    FileMissing,

    /** The permission to use the file is gone, e.g. after moving to a new device. */
    AccessDenied,

    /** The file can't be read right now, e.g. because it is still downloading. */
    Unreadable,

    /** The file is not a backup or is damaged. */
    Invalid,

    /** The file was written by a newer version of the app. */
    TooNew,

    WriteFailed,
}

class SyncFileException(
    val error: SyncError,
    cause: Throwable? = null,
) : Exception(error.name, cause)

/** The one file that is used for syncing. */
interface SyncFile {
    /** An empty array if the file was just created. Use [readLimited]. @throws SyncFileException */
    suspend fun read(): ByteArray

    /** Replaces the content. @throws SyncFileException */
    suspend fun write(bytes: ByteArray)
}

class SyncFileReference(
    /** What is needed to find the file again, including the permission to use it. */
    val reference: String,
    val displayName: String,
)

/** Only available where files can be used without asking again: Android and desktop. */
interface SyncFileResolver {
    suspend fun toReference(file: PlatformFile): SyncFileReference

    fun resolve(reference: String): SyncFile
}

/**
 * Reads until the end but never loads more than [MAX_BACKUP_SIZE], in case the user picked a video by
 * accident. Doesn't ask for the size, because not every Android provider knows it.
 *
 * @param read like `InputStream.read`: buffer, offset and length, returns the count or -1 at the end.
 */
internal fun readLimited(read: (ByteArray, Int, Int) -> Int): ByteArray {
    var buffer = ByteArray(64 * 1024)
    var size = 0
    while (true) {
        if (size == buffer.size) buffer = buffer.copyOf(minOf(size * 2, MAX_BACKUP_SIZE + 1))
        val count = read(buffer, size, buffer.size - size)
        if (count < 0) return buffer.copyOf(size)
        size += count
        if (size > MAX_BACKUP_SIZE) throw SyncFileException(SyncError.Invalid)
    }
}
