package de.dbauer.expensetracker.shared.model.sync

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import de.dbauer.expensetracker.shared.ioDispatcher
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.bookmarkData
import io.github.vinceglb.filekit.name
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

/** Uses a file the user picked with the system dialog, which stays usable until it is released. */
class AndroidSyncFileResolver(
    private val context: Context,
) : SyncFileResolver {
    override suspend fun toReference(file: PlatformFile): SyncFileReference {
        // Takes the permission that outlives the app being closed.
        val reference = file.bookmarkData().bytes.decodeToString()
        if (!reference.startsWith("content://")) throw SyncFileException(SyncError.AccessDenied)
        return SyncFileReference(reference, file.name)
    }

    override fun resolve(reference: String): SyncFile {
        val uri = Uri.parse(reference)
        val hasPermission =
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission && it.isWritePermission
            }
        if (!hasPermission) throw SyncFileException(SyncError.AccessDenied)
        return AndroidSyncFile(context, uri)
    }
}

private class AndroidSyncFile(
    private val context: Context,
    private val uri: Uri,
) : SyncFile {
    override suspend fun read(): ByteArray =
        withContext(ioDispatcher) {
            try {
                context.contentResolver.openInputStream(uri)?.use { readLimited(it::read) }
                    ?: throw SyncFileException(SyncError.Unreadable)
            } catch (e: FileNotFoundException) {
                throw SyncFileException(SyncError.FileMissing, e)
            } catch (e: SecurityException) {
                throw SyncFileException(SyncError.AccessDenied, e)
            } catch (e: IOException) {
                throw SyncFileException(SyncError.Unreadable, e)
            }
        }

    override suspend fun write(bytes: ByteArray) {
        withContext(ioDispatcher) {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(openForWriting()).use { stream ->
                    // Some providers, Google Drive among them, don't truncate with the mode alone.
                    // Others hand out a pipe, which can't be truncated and doesn't have to be.
                    ignoreUnsupported { Os.ftruncate(stream.fd, 0) }
                    stream.write(bytes)
                    val stat = Os.fstat(stream.fd)
                    if (OsConstants.S_ISREG(stat.st_mode) && stat.st_size > bytes.size) {
                        throw IOException("The end of the previous content is still in the file")
                    }
                    ignoreUnsupported { Os.fsync(stream.fd) }
                }
            } catch (e: SecurityException) {
                throw SyncFileException(SyncError.AccessDenied, e)
            } catch (e: ErrnoException) {
                throw SyncFileException(SyncError.WriteFailed, e)
            } catch (e: IOException) {
                // Includes a missing file: it could be read just before, so it is only not writable.
                throw SyncFileException(SyncError.WriteFailed, e)
            }
        }
    }

    private fun openForWriting(): ParcelFileDescriptor {
        val resolver = context.contentResolver
        val descriptor =
            try {
                resolver.openFileDescriptor(uri, "wt")
            } catch (_: IllegalArgumentException) {
                resolver.openFileDescriptor(uri, "rwt")
            } catch (_: UnsupportedOperationException) {
                resolver.openFileDescriptor(uri, "rwt")
            }
        return descriptor ?: throw SyncFileException(SyncError.WriteFailed)
    }

    /** Real problems like a full storage are still thrown. */
    private inline fun ignoreUnsupported(block: () -> Unit) {
        try {
            block()
        } catch (e: ErrnoException) {
            if (e.errno !in unsupportedErrors) throw e
        }
    }

    private companion object {
        val unsupportedErrors =
            setOf(
                OsConstants.EINVAL,
                OsConstants.ENOSYS,
                OsConstants.EOPNOTSUPP,
                OsConstants.EPERM,
                OsConstants.EROFS,
            )
    }
}
