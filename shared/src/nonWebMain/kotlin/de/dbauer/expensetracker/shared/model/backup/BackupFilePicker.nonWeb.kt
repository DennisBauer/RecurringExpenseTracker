package de.dbauer.expensetracker.shared.model.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.write

@Composable
actual fun rememberBackupTargetPicker(onPick: (BackupTarget?) -> Unit): BackupTargetPicker {
    val launcher =
        rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { file ->
            onPick(file?.let { BackupTarget { bytes -> it.write(bytes) } })
        }
    return remember(launcher) {
        BackupTargetPicker { fileName ->
            val extension = fileName.substringAfterLast('.')
            launcher.launch(
                suggestedName = fileName.substringBeforeLast('.'),
                defaultExtension = extension,
                allowedExtensions = setOf(extension),
            )
        }
    }
}
