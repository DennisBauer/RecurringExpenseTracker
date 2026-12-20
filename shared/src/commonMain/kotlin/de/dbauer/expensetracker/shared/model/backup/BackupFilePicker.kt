package de.dbauer.expensetracker.shared.model.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size

/** The place the user chose for a new backup. */
fun interface BackupTarget {
    suspend fun write(bytes: ByteArray)
}

fun interface BackupTargetPicker {
    fun launch(fileName: String)
}

/** The file the user chose to restore. */
interface BackupSource {
    fun size(): Long

    suspend fun read(): ByteArray
}

fun interface BackupSourcePicker {
    fun launch()
}

/**
 * Asks where to save a backup: a dialog on Android, iOS and desktop, the downloads of the browser
 * on the web. The backup is created after picking, so nothing is lost if the system recreates the
 * app while the dialog is open. [onPick] receives null if the user cancels.
 */
@Composable
expect fun rememberBackupTargetPicker(onPick: (BackupTarget?) -> Unit): BackupTargetPicker

/**
 * Shows all files on purpose: cloud storage apps change the MIME type of backups, which would hide
 * them if the picker was filtered. The content is validated after picking instead.
 */
@Composable
fun rememberBackupSourcePicker(onPick: (BackupSource?) -> Unit): BackupSourcePicker {
    val launcher =
        rememberFilePickerLauncher(type = FileKitType.File()) { file ->
            onPick(file?.let(::FileKitBackupSource))
        }
    return remember(launcher) { BackupSourcePicker { launcher.launch() } }
}

private class FileKitBackupSource(
    private val file: PlatformFile,
) : BackupSource {
    override fun size(): Long = file.size()

    override suspend fun read(): ByteArray = file.readBytes()
}
