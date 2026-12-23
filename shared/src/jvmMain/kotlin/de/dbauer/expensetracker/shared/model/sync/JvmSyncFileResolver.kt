package de.dbauer.expensetracker.shared.model.sync

import de.dbauer.expensetracker.shared.ioDispatcher
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.absolutePath
import io.github.vinceglb.filekit.name
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class JvmSyncFileResolver : SyncFileResolver {
    override suspend fun toReference(file: PlatformFile): SyncFileReference =
        withContext(ioDispatcher) {
            try {
                // Unlike on Android, the save dialog only returns a path. Does nothing if the file exists.
                File(file.absolutePath()).createNewFile()
            } catch (e: IOException) {
                throw SyncFileException(SyncError.WriteFailed, e)
            }
            SyncFileReference(file.absolutePath(), file.name)
        }

    override fun resolve(reference: String): SyncFile = JvmSyncFile(File(reference))
}

private class JvmSyncFile(
    private val file: File,
) : SyncFile {
    override suspend fun read(): ByteArray =
        withContext(ioDispatcher) {
            try {
                if (!file.exists()) throw SyncFileException(SyncError.FileMissing)
                file.inputStream().use { readLimited(it::read) }
            } catch (e: SecurityException) {
                throw SyncFileException(SyncError.AccessDenied, e)
            } catch (e: IOException) {
                throw SyncFileException(SyncError.Unreadable, e)
            }
        }

    override suspend fun write(bytes: ByteArray) {
        withContext(ioDispatcher) {
            val target =
                try {
                    // Moving a file over a link would replace the link and never reach the real file.
                    if (Files.isSymbolicLink(file.toPath())) file.toPath().toRealPath().toFile() else file
                } catch (e: IOException) {
                    throw SyncFileException(SyncError.WriteFailed, e)
                }
            // A copy next to the file is moved over it, so a crash never leaves half a file.
            val temporary = File(target.parentFile, "${target.name}.tmp")
            try {
                temporary.writeBytes(bytes)
                try {
                    Files.move(
                        temporary.toPath(),
                        target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (e: SecurityException) {
                temporary.delete()
                throw SyncFileException(SyncError.AccessDenied, e)
            } catch (e: IOException) {
                temporary.delete()
                throw SyncFileException(SyncError.WriteFailed, e)
            }
        }
    }
}
